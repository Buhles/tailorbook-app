package za.co.tailorbook.app

import android.app.Application
import android.content.Context
import androidx.test.runner.AndroidJUnitRunner

/** Sets up the tests' own database before anything else starts, also before a sync that was still waiting. */
class TestRunner : AndroidJUnitRunner() {
    override fun newApplication(loader: ClassLoader, name: String, context: Context): Application =
        super.newApplication(loader, name, context).also { TestApp.init(it) }
}
