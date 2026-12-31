plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "za.co.tailorbook.app"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "za.co.tailorbook.app"
        minSdk = 26 // Android 8 and newer
        targetSdk = 37
        versionCode = 2 // plus 1 for every new version users get
        versionName = "1.0.1"

        testInstrumentationRunner = "za.co.tailorbook.app.TestRunner"
    }

    // Where the Laravel site is. The code reads it as BuildConfig.API_URL (see Api.kt).
    // - debug (what Run installs): the PC, with `php artisan serve --host=0.0.0.0 --port=8000` running.
    //   If the PC's IP changes (run `ipconfig`), change it here.
    // - release (the real app): the live website.
    buildTypes {
        debug {
            buildConfigField("String", "API_URL", "\"http://192.168.1.235:8000\"")
            // What Run installs is a separate app ("TailorBook Dev"), so it can sit next to the real one.
            applicationIdSuffix = ".debug"
        }
        release {
            buildConfigField("String", "API_URL", "\"https://app.tailorbook.co.za\"")
            // Off: in an earlier app, turning it on made the release app crash at start-up.
            optimization {
                enable = false
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true // makes the BuildConfig class, so the code can read API_URL
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.work.runtime.ktx) // WorkManager: syncs when the internet comes back (SyncWorker.kt)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
