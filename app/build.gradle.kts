plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.google.services)
}

android {

    // Application namespace.
    namespace = "com.safesasti.app"

    // Android SDK used to compile the application.
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        buildConfigField("boolean", "ESCALATION_EMULATOR", "false")
        buildConfigField("boolean", "ESCALATION_LIVE_TEST", "false")
        buildConfigField("boolean", "ADAPTIVE_RCMS", "false")

        // Unique application identifier.
        applicationId = "com.safesasti.app"

        // Supported Android API levels.
        minSdk = 24
        //noinspection OldTargetApi
        targetSdk = 36

        // Application version information.
        versionCode = 5
        versionName = "0.5.0-beta"

        // Runner used for Android instrumented tests.
        testInstrumentationRunner =
            "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            // Permit controlled live testing only in a debuggable build.
            // Keep Firebase routing and normal SOS/FCM behavior on the live project.
            buildConfigField("boolean", "ESCALATION_LIVE_TEST", "true")
            buildConfigField("boolean", "ADAPTIVE_RCMS", "true")
        }

        release {

            // Keep release optimization disabled during development.
            optimization {
                enable = false
            }
        }

        create("escalationTest") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".escalationtest"
            matchingFallbacks += "debug"
            buildConfigField("boolean", "ESCALATION_EMULATOR", "true")
            buildConfigField("boolean", "ESCALATION_LIVE_TEST", "false")
            buildConfigField("boolean", "ADAPTIVE_RCMS", "true")
        }
    }

    buildFeatures {
        buildConfig = true
    }

    // Java source and target compatibility.
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {

    // AndroidX activity and interface components.
    implementation(libs.activity)
    implementation(libs.appcompat)
    implementation(libs.constraintlayout)
    implementation(libs.material)
    implementation(libs.core.splashscreen)

    // Firebase version management.
    implementation(platform(libs.firebase.bom))

    // Firebase database and authentication services.
    implementation(libs.firebase.firestore)
    implementation(libs.firebase.auth)

    // Firebase cloudmessaging services
    implementation(libs.firebase.messaging)

    // HTTP client used for OTP backend communication.
    implementation(libs.okhttp)

    // Local unit testing.
    testImplementation(libs.junit)

    // Android instrumented and interface testing.
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.ext.junit)
}
