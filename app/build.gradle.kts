import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

val version = Properties().apply { rootProject.file("version.properties").inputStream().use(::load) }

android {
    namespace = "io.github.jd2005l.budgetcopilot"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "io.github.jd2005l.budgetcopilot"
        minSdk = 33
        targetSdk = 37
        versionCode = version.getProperty("versionCode").toInt()
        versionName = version.getProperty("versionName")
        // For trying the bank guide against a pretend bank on a test phone. Always empty in a published build.
        val practiceBank = providers.gradleProperty("practiceBank").getOrElse("")
        buildConfigField("String", "PRACTICE_BANK", "\"$practiceBank\"")
        // The same for a pretend OpenAI. Only builds like these may use an address without https.
        val practiceAi = providers.gradleProperty("practiceAi").getOrElse("")
        buildConfigField("String", "PRACTICE_AI", "\"$practiceAi\"")
        manifestPlaceholders["cleartext"] = practiceAi.isNotEmpty() || practiceBank.isNotEmpty()
    }

    // The real key exists only in the release workflow (.github/workflows/release.yml). Anywhere
    // else a release build gets the local debug key, so it can never pass for a published one.
    val keystore = System.getenv("BC_KEYSTORE")
    signingConfigs {
        if (keystore != null) create("published") {
            storeFile = file(keystore)
            storePassword = System.getenv("BC_KEYSTORE_PASSWORD")
            keyAlias = System.getenv("BC_KEY_ALIAS")
            keyPassword = System.getenv("BC_KEYSTORE_PASSWORD")
        }
    }
    buildTypes {
        release {
            signingConfig = signingConfigs.getByName(if (keystore != null) "published" else "debug")
            isMinifyEnabled = true
            // It records the folder's git state, so a rebuild from a download would differ. release.json names the commit.
            vcsInfo.include = false
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    // An encrypted block only Google can read. Left out so that everything in the APK can be checked.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions.unitTests.isReturnDefaultValues = true
}

dependencies {
    implementation(project(":money"))

    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.browser:browser:1.10.0")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.core:core-ktx:1.20.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation("androidx.work:work-runtime-ktx:2.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")

    testImplementation("junit:junit:4.13.2")
}
