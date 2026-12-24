plugins {
    id("com.android.application")
}

// the release's number, worked out by GitHub Actions
val run = System.getenv("DRIZZLE_NUMBER") ?: "0"
// the file with Drizzle's signing key, which only releases have
val signingKey: String? = System.getenv("DRIZZLE_KEY_FILE")

android {
    namespace = "app.drizzle"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.drizzle"
        minSdk = 28
        targetSdk = 36
        // every release gets a higher number, so the phone accepts it as an update
        versionCode = run.toInt().coerceAtLeast(1)
        versionName = "1.0.$run"
    }

    // one key for all releases, so each can update the installed app. It isn't in the code: GitHub keeps it as a secret
    signingConfigs {
        if (signingKey != null) create("drizzle") {
            storeFile = file(signingKey)
            storePassword = System.getenv("DRIZZLE_KEY_PASSWORD")
            keyAlias = "drizzle"
            keyPassword = System.getenv("DRIZZLE_KEY_PASSWORD")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.findByName("drizzle") ?: signingConfigs.getByName("debug")
        }
    }

    buildFeatures { buildConfig = true }

    // the one lint check that matters here: calls that older phones don't have
    lint {
        checkOnly += setOf("NewApi", "MissingPermission", "InlinedApi")
        abortOnError = true
        checkReleaseBuilds = true
    }

    testOptions { unitTests { isIncludeAndroidResources = true } }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
}

tasks.withType<Test>().configureEach {
    maxHeapSize = "3g"
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}
