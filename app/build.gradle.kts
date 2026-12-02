import groovy.json.JsonSlurper

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val versionFile = rootProject.file("version.json")
@Suppress("UNCHECKED_CAST")
val versionMeta = JsonSlurper().parse(versionFile) as Map<String, Any>
val appVersionName = versionMeta["version"]?.toString() ?: "1.0.0"
val appVersionCode = (versionMeta["versionCode"] as? Number)?.toInt() ?: 100

android {
    namespace = "io.analoggeek.freestorage"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.analoggeek.freestorage"
        minSdk = 26
        targetSdk = 35
        versionCode = appVersionCode
        versionName = appVersionName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }

        buildConfigField("String", "GITHUB_REPO", "\"Analoggeek/FreeStorageAndroid-\"")
        buildConfigField("String", "SAF_AUTHORITY", "\"io.analoggeek.freestorage.documents\"")
        buildConfigField("String", "ENGINE_FLAVOR", "\"rclone-extra v1.76.0\"")
    }

    signingConfigs {
        create("release") {
            storeFile = file(System.getenv("FREESTORAGE_KEYSTORE") ?: "keystore/freestorage-release.p12")
            storeType = "PKCS12"
            storePassword = System.getenv("FREESTORAGE_KEYSTORE_PASSWORD") ?: "freestorage2026"
            keyAlias = System.getenv("FREESTORAGE_KEY_ALIAS") ?: "freestorage"
            keyPassword = System.getenv("FREESTORAGE_KEY_PASSWORD") ?: "freestorage2026"
            enableV1Signing = true
            enableV2Signing = true
            enableV3Signing = true
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("release")
            isDebuggable = true
        }
        release {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64")
            isUniversalApk = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        jniLibs {
            // Required on Android 10+ so PackageManager extracts librclone.so to
            // applicationInfo.nativeLibraryDir with executable SELinux permissions.
            useLegacyPackaging = true
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.browser:browser:1.8.0")
    implementation("androidx.documentfile:documentfile:1.0.1")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
