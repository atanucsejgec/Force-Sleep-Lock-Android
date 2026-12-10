import java.util.Properties

plugins {
    id("com.android.application")
}

// Release key lives outside the repo: ~/.force-sleep-keystore.properties
val keyProps = Properties().apply {
    val f = file(System.getProperty("user.home") + "/.force-sleep-keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

// The owner's real PIN rule is private and not in this repo (app/src/pinPrivate, git-ignored).
// Without it the app uses a fixed PIN: ./gradlew ... -PforceSleepLitePin=<6 or more digits>
val privatePin = file("src/pinPrivate/java").isDirectory
val litePin = providers.gradleProperty("forceSleepLitePin").getOrElse("")
if (!privatePin) require(litePin.matches(Regex("\\d{6,}"))) {
    "Set a night PIN of 6 or more digits: -PforceSleepLitePin=<digits>"
}

android {
    namespace = "com.forcesleep"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.forcesleep.lite"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
        buildConfigField("String", "LITE_PIN", "\"$litePin\"")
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
            // Shrinks the APK for low-end phones and makes the code harder to read back.
            isMinifyEnabled = true
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
    }

    sourceSets {
        getByName("main").kotlin.directories.add(if (privatePin) "src/pinPrivate/java" else "src/pinExample/java")
        if (privatePin) getByName("test").kotlin.directories.add("src/testPinPrivate/java")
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
