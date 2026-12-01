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

        // Unique application identifier.
        applicationId = "com.safesasti.app"

        // Supported Android API levels.
        minSdk = 24
        //noinspection OldTargetApi
        targetSdk = 36

        // Application version information.
        versionCode = 2
        versionName = "0.2.0-beta"

        // Runner used for Android instrumented tests.
        testInstrumentationRunner =
            "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {

            // Keep release optimization disabled during development.
            optimization {
                enable = false
            }
        }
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
    implementation("com.google.firebase:firebase-messaging")

    // HTTP client used for OTP backend communication.
    implementation(libs.okhttp)

    // Local unit testing.
    testImplementation(libs.junit)

    // Android instrumented and interface testing.
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.ext.junit)
}
