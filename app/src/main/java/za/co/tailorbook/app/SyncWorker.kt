package za.co.tailorbook.app

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit
import org.json.JSONException

// Automatic sync. SyncWorker.schedule() asks Android: "sync as soon as there is internet".
// With internet that is straight away. Without, Android waits and does it when the internet is back,
// even when the app is closed or the phone was restarted.
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        // The app may be closed: Android can start only this.
        Auth.init(applicationContext)
        Lock.init(applicationContext)
        Db.init(applicationContext)

        try {
            Sync.syncNow()
        } catch (e: ApiException) {
            // 401 logged out, 403 switched off: trying again won't help, the app shows what to do.
            return if (e.status == 401 || e.status == 403) Result.success() else Result.retry()
        } catch (e: JSONException) {
            return Result.retry()
        }

        // A change made while this was busy still has to go.
        return if (Customers.countWaiting() > 0) Result.retry() else Result.success()
    }

    companion object {
        fun schedule(context: Context) {
            val request = OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.LINEAR, 30, TimeUnit.SECONDS)
                .build()

            // KEEP: one waiting sync is enough, it sends everything.
            WorkManager.getInstance(context).enqueueUniqueWork("sync", ExistingWorkPolicy.KEEP, request)
        }
    }
}
