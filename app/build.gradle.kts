import java.util.Properties

plugins {
    id("com.android.application")
}

// Release key lives outside the repo: ~/.force-sleep-keystore.properties
val keyProps = Properties().apply {
    val f = file(System.getProperty("user.home") + "/.force-sleep-keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "com.forcesleep"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.forcesleep"
        minSdk = 26
        targetSdk = 37
        versionCode = 4
        versionName = "1.2.0"
    }

    signingConfigs {
        if (keyProps.isNotEmpty()) create("release") {
            storeFile = file(keyProps.getProperty("storeFile"))
            storePassword = keyProps.getProperty("storePassword")
            keyAlias = keyProps.getProperty("keyAlias")
            keyPassword = keyProps.getProperty("keyPassword")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
    }

    buildFeatures { buildConfig = true }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
