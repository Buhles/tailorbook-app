package za.co.tailorbook.app

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File

// "Export to Excel", the same file as on the website. Needs internet: the server makes the file.
object Export {

    private const val EXCEL = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

    private var folder: File? = null

    fun init(context: Context) {
        folder = File(context.applicationContext.cacheDir, "exports")
    }

    // GET /customer/export -> CustomerController@export
    suspend fun share(context: Context) {
        Sync.syncNow() // first send what is waiting, so the file is complete

        val file = File(folder!!.apply { mkdirs() }, "customers.xlsx")
        Api.download("/customer/export", EXCEL, file)

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND)
            .setType(EXCEL)
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = android.content.ClipData.newRawUri("customers.xlsx", uri)
        context.startActivity(Intent.createChooser(send, "Share customers.xlsx"))
    }

    /** On logout: nobody else on this phone may find the file. */
    fun deleteFiles() {
        folder?.deleteRecursively()
    }
}
