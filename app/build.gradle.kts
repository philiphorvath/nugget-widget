plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val buildNumber = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()

android {
    namespace = "io.philiphorvath.nugget"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.philiphorvath.nugget"
        minSdk = 26
        targetSdk = 35
        versionCode = buildNumber
        versionName = "1.0.$buildNumber"
    }

    // Fixed key committed to the repo so every build can update the installed app.
    // It only proves "same app as before" for sideloading; it protects no data.
    signingConfigs {
        create("fixed") {
            storeFile = file("signing.keystore")
            storePassword = "nuggetwidget"
            keyAlias = "nugget"
            keyPassword = "nuggetwidget"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("fixed")
        }
        debug {
            signingConfig = signingConfigs.getByName("fixed")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}
