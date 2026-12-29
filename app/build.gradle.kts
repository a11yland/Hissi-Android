import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// The transit.accessibility.cloud Bearer token, machine-local in
// local.properties (gitignored). CI only assembles — an empty token builds
// fine and simply fails requests at runtime.
val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use(::load)
}
val transitToken: String = localProperties.getProperty("hissi.transitToken") ?: ""
// Maps SDK key, restricted to package + signing SHA-1 (safe inside the APK,
// still kept out of the repo). Empty on CI — the snippet then renders blank,
// the open-in-maps action keeps working.
val mapsApiKey: String = localProperties.getProperty("hissi.mapsApiKey") ?: ""
// Play upload keystore, machine-local like the tokens above (the .jks and its
// passwords never enter the repo). Absent on CI, which only assembles debug —
// the release build type then simply stays unsigned.
val uploadStoreFile: String? = localProperties.getProperty("hissi.upload.storeFile")

android {
    namespace = "com.a11yland.hissi"
    // Current AndroidX stables (core-ktx 1.19+, Compose BOM 2026.08) require
    // compiling against 37; targetSdk deliberately stays at 36 (issue #8).
    compileSdk = 37

    defaultConfig {
        // Matches the iOS bundle id — deliberately not lowercase; the code
        // namespace above stays so.
        applicationId = "com.a11yland.Hissi"
        minSdk = 26
        targetSdk = 36
        versionCode = 10
        versionName = "1.7.0"
        // Escaped: a token containing " or \ must not break the generated
        // source with a cryptic compile error.
        val escapedToken = transitToken.replace("\\", "\\\\").replace("\"", "\\\"")
        buildConfigField("String", "TRANSIT_TOKEN", "\"$escapedToken\"")
        manifestPlaceholders["mapsApiKey"] = mapsApiKey
        // Only the Play screenshot tests (scripts/screenshots.sh) are
        // instrumented; CI's tests stay on the JVM (:core, and the Compose
        // UI tests under Robolectric in app/src/testDebug).
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (uploadStoreFile != null) {
            create("upload") {
                storeFile = rootProject.file(uploadStoreFile)
                storePassword = localProperties.getProperty("hissi.upload.storePassword")
                keyAlias = localProperties.getProperty("hissi.upload.keyAlias")
                keyPassword = localProperties.getProperty("hissi.upload.keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = signingConfigs.findByName("upload")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildToolsVersion = "36.0.0"

    // Compose UI tests on the JVM (Robolectric), in app/src/testDebug: debug
    // only, because they run the app in demo mode (DemoMode, ignored by
    // release builds). Robolectric needs the merged resources.
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }

    // Android lint runs on CI (`:app:lintDebug`). Errors fail the build;
    // the accessibility checks are raised to errors so a missing label or a
    // non-focusable clickable view cannot slip through as a warning. They
    // cover Views and resources; Compose semantics are checked by the UI
    // tests (app/src/testDebug). Plain warnings stay warnings; there is no
    // baseline — the errors lint found when it joined CI were fixed.
    lint {
        abortOnError = true
        error += setOf(
            "ContentDescription",
            "ClickableViewAccessibility",
            "KeyboardInaccessibleWidget",
            "LabelFor",
            "GetContentDescriptionOverride",
            // Text below 12 sp.
            "SmallSp",
        )
    }
}

dependencies {
    implementation(project(":core"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.fragment)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.ktor.client.okhttp)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.compose.ui)
    implementation(libs.compose.material.icons.extended)
    implementation(libs.maps.compose)
    implementation(libs.glance.appwidget)
    implementation(libs.glance.material3)
    implementation(libs.androidx.work.runtime)
    implementation(libs.play.review.ktx)
    implementation(libs.reorderable)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)

    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.compose.ui.test.junit4.accessibility)
    testImplementation(libs.robolectric)
    testImplementation(libs.junit)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.ext.junit)
    // A WorkManager for the UI tests: Robolectric does not run the startup
    // initializer, and the alerts toggle schedules work.
    testImplementation(libs.androidx.work.testing)
    // The empty activity createComposeRule() hosts content in
    // (SemanticsChecksTest); Robolectric only starts declared activities.
    debugImplementation(libs.compose.ui.test.manifest)

    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
}
