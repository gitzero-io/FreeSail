import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// Supabase address and public (anon) key, from local.properties (not in git):
//   freesail.supabaseUrl=http://10.0.2.2:54321   (emulator -> your Mac's local stack)
//   freesail.supabaseAnonKey=...
//   freesail.release.supabaseUrl=https://<project>.supabase.co   (used by release builds)
//   freesail.release.supabaseAnonKey=...
val localProps = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
val RELEASE_POST_PAGE = "https://gitzero-io.github.io/FreeSail/post/"
val RELEASE_SHARE_PAGE = "https://gitzero-io.github.io/FreeSail/a/"
val RELEASE_NOTE_PAGE = "https://gitzero-io.github.io/FreeSail/note/"
val RELEASE_LINK_PAGE = "https://gitzero-io.github.io/FreeSail/tv/"
// Self-update: the version file on the website, and where update APKs may come from.
// 0.8.4 and older read version.json and offer whatever it lists, even to a TV that can't install it,
// so that file stays on 0.8.5, the bridge. Newer ones read this file, which says which Android a version is for.
val RELEASE_VERSION_URL = "https://gitzero-io.github.io/FreeSail/updates.json"
val RELEASE_UPDATE_PREFIX = "https://github.com/gitzero-io/FreeSail/releases/download/"
fun prop(key: String, default: String) = (localProps.getProperty(key) ?: default).replace("\"", "")

// Release signing key, kept outside the repo (default ~/freesail-keystore.properties;
// override with freesail.signingProperties in local.properties). Without it, release
// builds are produced unsigned.
val signingProps = Properties().apply {
    val path = localProps.getProperty("freesail.signingProperties")
        ?: "${System.getProperty("user.home")}/freesail-keystore.properties"
    file(path).takeIf { it.exists() }?.inputStream()?.use { load(it) }
}

// Google Play build: ./gradlew :app:bundleRelease -Pfreesail.play
// Uses the package name reserved in Play Console, and never offers GitHub updates
// (no update URL can match the prefix), because Play delivers them.
val playBuild = hasProperty("freesail.play")

android {
    namespace = "app.freesail.tv"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = if (playBuild) "com.freesail.app" else "app.freesail.tv"
        minSdk = 24 // Required by Material 3 1.5.0 and Play automatic protection
        targetSdk = 37
        // -Pfreesail.versionCode=N overrides, only for testing self-updates locally.
        versionCode = (findProperty("freesail.versionCode") as String?)?.toInt() ?: 23
        versionName = "0.17.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "SUPABASE_URL", "\"${prop("freesail.supabaseUrl", "http://10.0.2.2:54321")}\"")
        buildConfigField("String", "SUPABASE_ANON_KEY", "\"${prop("freesail.supabaseAnonKey", "")}\"")
        // Phone page for "Post an app" (the TV shows it as a QR code). Debug builds can
        // point at a local copy with freesail.postPageUrl; release builds use the live one.
        buildConfigField("String", "POST_PAGE_URL", "\"${prop("freesail.postPageUrl", RELEASE_POST_PAGE)}\"")
        buildConfigField("String", "VERSION_URL", "\"${prop("freesail.versionUrl", RELEASE_VERSION_URL)}\"")
        buildConfigField("String", "SHARE_PAGE_URL", "\"${prop("freesail.sharePageUrl", RELEASE_SHARE_PAGE)}\"")
        buildConfigField("String", "NOTE_PAGE_URL", "\"${prop("freesail.notePageUrl", RELEASE_NOTE_PAGE)}\"")
        buildConfigField("String", "LINK_PAGE_URL", "\"${prop("freesail.linkPageUrl", RELEASE_LINK_PAGE)}\"")
        buildConfigField("String", "UPDATE_APK_PREFIX", "\"${prop("freesail.updateApkPrefix", RELEASE_UPDATE_PREFIX)}\"")
        // Google Play doesn't allow apps that lead to sexual content, so its build has no 18+ section.
        buildConfigField("boolean", "ADULT_SECTION", (!playBuild).toString())
        // Installing through Shizuku skips Android's question, which Play's build keeps.
        buildConfigField("boolean", "SHIZUKU", (!playBuild).toString())
        manifestPlaceholders["shizuku"] = (!playBuild).toString()
    }

    signingConfigs {
        if (signingProps.getProperty("storeFile") != null) create("release") {
            storeFile = file(signingProps.getProperty("storeFile"))
            storePassword = signingProps.getProperty("storePassword")
            keyAlias = signingProps.getProperty("keyAlias")
            keyPassword = signingProps.getProperty("keyPassword")
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
            // Release builds talk to the hosted project (freesail.release.* in local.properties).
            buildConfigField("String", "SUPABASE_URL", "\"${prop("freesail.release.supabaseUrl", "")}\"")
            buildConfigField("String", "SUPABASE_ANON_KEY", "\"${prop("freesail.release.supabaseAnonKey", "")}\"")
            buildConfigField("String", "POST_PAGE_URL", "\"$RELEASE_POST_PAGE\"")
            buildConfigField("String", "VERSION_URL", "\"$RELEASE_VERSION_URL\"")
            buildConfigField("String", "SHARE_PAGE_URL", "\"$RELEASE_SHARE_PAGE\"")
            buildConfigField("String", "NOTE_PAGE_URL", "\"$RELEASE_NOTE_PAGE\"")
            buildConfigField("String", "LINK_PAGE_URL", "\"$RELEASE_LINK_PAGE\"")
            buildConfigField("String", "UPDATE_APK_PREFIX", if (playBuild) "\"https://updates.invalid/\"" else "\"$RELEASE_UPDATE_PREFIX\"")
            // R8: removes unused code and resources and shortens names, in the GitHub APK and the
            // Play bundle alike. Keep the mapping file of every release: docs/runbooks/release-mapping.md.
            optimization {
                enable = true
                keepRules { files.add(file("proguard-rules.pro")) } // on top of Android's own rules
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    // Keep every language in Play downloads, for the language choice in Settings.
    bundle { language { enableSplit = false } }
    buildFeatures {
        compose = true
        buildConfig = true
        aidl = true // the Shizuku helper (install/IShellInstaller)
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.tv.material)
    implementation(libs.androidx.compose.material3)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.qrcodegen)
    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
