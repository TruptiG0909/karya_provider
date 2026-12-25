import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
}

val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

fun localProp(key: String): String =
    (localProperties.getProperty(key) ?: System.getenv(key) ?: "").trim()

val supabaseUrl = localProp("SUPABASE_URL").trimEnd('/')
val supabaseAnonKey = localProp("SUPABASE_ANON_KEY")
require(!supabaseAnonKey.startsWith("sb_secret_") && !supabaseAnonKey.contains("service_role")) {
    "SUPABASE_ANON_KEY must be the anon/publishable key. Never put the service-role key in the app."
}

// Upload key for Play, read from keystore.properties in the project root (git-ignored) or, on CI, from
// environment variables of the same names. Without it, release builds come out unsigned; Android Studio's
// "Generate Signed App Bundle" still works and signs them with the key chosen there.
val keystoreProperties = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

fun signingProp(key: String): String =
    (keystoreProperties.getProperty(key) ?: System.getenv(key) ?: "").trim()

val uploadStoreFile = signingProp("KARYA_UPLOAD_STORE_FILE")
val hasUploadKey = uploadStoreFile.isNotEmpty()

android {
    namespace = "com.truptighugase.karyaprovider"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.truptighugase.karyaprovider"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("String", "SUPABASE_URL", "\"$supabaseUrl\"")
        buildConfigField("String", "SUPABASE_ANON_KEY", "\"$supabaseAnonKey\"")
    }

    buildFeatures {
        buildConfig = true
    }

    signingConfigs {
        if (hasUploadKey) {
            create("upload") {
                storeFile = rootProject.file(uploadStoreFile)
                storePassword = signingProp("KARYA_UPLOAD_STORE_PASSWORD")
                keyAlias = signingProp("KARYA_UPLOAD_KEY_ALIAS")
                keyPassword = signingProp("KARYA_UPLOAD_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            // R8 shrinks, optimizes and obfuscates the whole app. Rules: src/main/keepRules/rules.keep
            // (libraries such as OkHttp and Glide bring their own).
            optimization {
                enable = true
            }
            isDebuggable = false
            if (hasUploadKey) signingConfig = signingConfigs.getByName("upload")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(libs.activity)
    implementation(libs.appcompat)
    implementation(libs.constraintlayout)
    implementation(libs.material)
    implementation(libs.recyclerview)
    implementation(libs.swiperefreshlayout)
    implementation(libs.exifinterface)

    // Supabase REST / Auth / Storage over plain HTTP
    implementation(libs.okhttp)
    // Service and booking photos
    implementation(libs.glide)

    testImplementation(libs.junit)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.ext.junit)
}

// A release must never ship without the Supabase settings (the app would only show "not configured").
val checkReleaseConfig by tasks.registering {
    val configured = supabaseUrl.startsWith("https://") && supabaseAnonKey.isNotEmpty()
    doLast {
        check(configured) {
            "Release build stopped: set SUPABASE_URL (https://...) and SUPABASE_ANON_KEY in local.properties or the environment."
        }
    }
}
tasks.matching { it.name == "preReleaseBuild" }.configureEach { dependsOn(checkReleaseConfig) }
