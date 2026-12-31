package za.co.tailorbook.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** No change made on the phone may ever get lost. The answers look like those of CustomerSyncController. */
@RunWith(AndroidJUnit4::class)
class OfflineChangesTest {

    private val updated = TestApp.updatedCustomer

    @Before
    fun emptyPhone() = runBlocking { Db.clear() }

    private fun customer(uuid: String = "a", waist: Double? = 30.0, name: String = "Thandi") =
        Customer(uuid, name, "", null, null, null, Customers.MEASUREMENTS.keys.associateWith { if (it == "waist") waist else null })

    /** How the server sends a customer. */
    private fun online(version: Int, waist: Double? = 30.0, deleted: Boolean = false, uuid: String = "a"): JSONObject {
        val data = JSONObject().put("uuid", uuid).put("sync_version", version).put("deleted", deleted)
            .put("first_name", "Thandi").put("last_name", "")
        for (column in listOf("phone", "due_date", "notes") + Customers.MEASUREMENTS.keys) data.put(column, JSONObject.NULL)
        return data.put("waist", waist ?: JSONObject.NULL)
    }

    private fun take() = runBlocking { Db.transaction { Customers.takeWaiting(it) } }

    private fun answer(change: Customers.Change, status: String, customer: JSONObject?) = runBlocking {
        Db.transaction { Customers.handleAnswer(it, change, JSONObject().put("status", status).put("customer", customer ?: JSONObject.NULL)) }
    }

    private fun fromServer(data: JSONObject) = runBlocking { Db.transaction { Customers.saveFromServer(it, data) } }
    private fun save(customer: Customer) = runBlocking { Customers.save(customer) }
    private fun delete(uuid: String = "a") = runBlocking { Customers.delete(uuid) }
    private fun find(uuid: String = "a") = runBlocking { Customers.find(uuid) }
    private fun notOnline() = runBlocking { Customers.countNotOnline() }

    @Test
    fun updatingTheAppKeepsTheCustomers() {
        assertEquals("Old Customer", updated?.name)
        assertEquals(30.5, updated?.measurements?.get("waist"))
        assertFalse(updated!!.isWaiting)
    }

    @Test
    fun aNewCustomerWaitsAndIsThenSavedOnline() {
        save(customer())
        assertTrue(find()!!.isWaiting)

        val change = take().single()
        assertEquals(0, change.data.getInt("base_version"))
        assertEquals(30.0, change.data.getDouble("waist"), 0.0)
        assertTrue(change.data.isNull("phone"))

        answer(change, "saved", online(1))
        assertFalse(find()!!.isWaiting)
        assertEquals(0, take().size)
        assertEquals(0, notOnline())
    }

    @Test
    fun aChangeMadeWhileSendingIsSentToo() {
        save(customer(waist = 30.0))
        val first = take().single()
        save(customer(waist = 33.0))
        answer(first, "saved", online(1, waist = 30.0))

        assertEquals(33.0, find()!!.measurements["waist"])
        val second = take().single()
        assertEquals(1, second.data.getInt("base_version"))
        assertEquals(33.0, second.data.getDouble("waist"), 0.0)
    }

    @Test
    fun deletingWhileSendingIsSentToo() {
        save(customer())
        val add = take().single()
        delete()
        answer(add, "saved", online(1))

        assertNull(find())
        val change = take().single()
        assertTrue(change.data.getBoolean("deleted"))
        assertEquals(1, change.data.getInt("base_version"))
        answer(change, "saved", online(2, deleted = true))
        assertEquals(0, notOnline())
    }

    @Test
    fun aLostAnswerIsNotAConflict() {
        fromServer(online(3))
        save(customer(waist = 31.0))
        take() // reached the server as version 4, but the answer got lost
        save(customer(waist = 32.0))
        take() // no internet at all
        save(customer(waist = 33.0))

        val change = take().single()
        assertEquals(3, change.data.getInt("base_version"))
        answer(change, "conflict", online(4, waist = 31.0))

        assertNull(find()!!.conflict)
        val again = take().single()
        assertEquals(4, again.data.getInt("base_version"))
        assertEquals(33.0, again.data.getDouble("waist"), 0.0)
    }

    @Test
    fun theNewestFromTheServerNeverOverwritesAWaitingChange() {
        fromServer(online(1, waist = 30.0))
        save(customer(waist = 31.0))
        fromServer(online(2, waist = 99.0))
        fromServer(online(3, deleted = true))

        assertEquals(31.0, find()!!.measurements["waist"])
        assertEquals(1, take().single().data.getInt("base_version"))
    }

    @Test
    fun aRealConflictWaitsForTheUserWhoKeepsThePhone() {
        fromServer(online(1))
        save(customer(waist = 31.0))
        answer(take().single(), "conflict", online(2, waist = 40.0))

        assertEquals(31.0, find()!!.measurements["waist"])
        assertEquals(40.0, find()!!.conflict!!.online!!.measurements["waist"])
        assertEquals("nothing is sent until the user chooses", 0, take().size)
        assertEquals(1, notOnline())

        runBlocking { Customers.solveConflict("a", keepThisPhone = true) }
        val change = take().single()
        assertEquals(2, change.data.getInt("base_version"))
        assertEquals(31.0, change.data.getDouble("waist"), 0.0)
    }

    @Test
    fun aRealConflictWhereTheUserKeepsTheOnlineOne() {
        fromServer(online(1))
        save(customer(waist = 31.0))
        answer(take().single(), "conflict", online(2, waist = 40.0))
        runBlocking { Customers.solveConflict("a", keepThisPhone = false) }

        assertEquals(40.0, find()!!.measurements["waist"])
        assertNull(find()!!.conflict)
        assertEquals(0, notOnline())
    }

    @Test
    fun aCustomerDeletedOnlineCanBeKeptOrDeleted() {
        for (keep in listOf(true, false)) {
            emptyPhone()
            fromServer(online(1))
            save(customer(waist = 31.0))
            answer(take().single(), "conflict", online(2, deleted = true))
            assertNotNull(find()!!.conflict)
            assertNull(find()!!.conflict!!.online)

            runBlocking { Customers.solveConflict("a", keepThisPhone = keep) }
            if (keep) assertEquals(2, take().single().data.getInt("base_version")) else assertNull(find())
        }
    }

    @Test
    fun deletingHereWhileChangedOnlineBringsTheCustomerBack() {
        fromServer(online(1))
        delete()
        assertNull(find())
        answer(take().single(), "conflict", online(2, waist = 40.0))

        assertEquals(40.0, find()!!.measurements["waist"])
        assertEquals(0, notOnline())
    }

    @Test
    fun aCustomerNeverSentIsSimplyRemoved() {
        save(customer())
        delete()
        assertEquals(0, take().size)
        assertEquals(0, notOnline())
    }

    @Test
    fun aRefusedChangeStaysOnThePhoneUntilCorrected() {
        save(customer(name = "Bad"))
        val change = take().single()
        val errors = JSONObject().put("first_name", JSONArray().put("Not allowed."))
        runBlocking { Db.transaction { Customers.handleAnswer(it, change, JSONObject().put("status", "invalid").put("errors", errors)) } }

        assertEquals("Not allowed.", find()!!.error)
        assertEquals(0, take().size)
        save(customer(name = "Good"))
        assertNull(find()!!.error)
        assertEquals("Good", take().single().data.getString("first_name"))
    }

    @Test
    fun moreThanFiftyChangesAreAllSent() {
        repeat(120) { save(customer(uuid = "c$it")) }
        val sent = mutableSetOf<String>()
        while (true) {
            val changes = take().ifEmpty { break }
            changes.forEach { sent += it.uuid; answer(it, "saved", online(sent.size, uuid = it.uuid)) }
        }
        assertEquals(120, sent.size)
        assertEquals(0, notOnline())
    }
}
