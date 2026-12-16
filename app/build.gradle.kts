plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Versi diisi oleh GitHub Actions (tag vX.Y.Z); default untuk build lokal.
val pyVersionName = System.getenv("PY_VERSION_NAME") ?: "1.0.0-local"
val pyVersionCode = (System.getenv("PY_VERSION_CODE") ?: "1").toInt()

android {
    namespace = "id.periyadi.pydroid"
    compileSdk = 35

    defaultConfig {
        applicationId = "id.periyadi.pydroid"
        minSdk = 29
        targetSdk = 35
        versionCode = pyVersionCode
        versionName = pyVersionName
    }

    // Rilis ditandatangani di GitHub Actions: kunci terenkripsi (keystore/signing.enc) + rotasi v3.
    // Build lokal tanpa PY_KEYSTORE_FILE memakai kunci debug.
    val releaseKs = System.getenv("PY_KEYSTORE_FILE")?.takeIf { file(it).exists() }
    signingConfigs {
        create("release") {
            if (releaseKs != null) {
                storeFile = file(releaseKs)
                storePassword = System.getenv("PY_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("PY_KEY_ALIAS")
                keyPassword = System.getenv("PY_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName(if (releaseKs != null) "release" else "debug")
        }
        debug {
            applicationIdSuffix = ".debug"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
    packaging {
        resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" }
    }
}

// auto-value-annotations (ditarik CameraX) hanya anotasi saat kompilasi; gagal diunduh di CI → dikecualikan.
configurations.all { exclude(group = "com.google.auto.value", module = "auto-value-annotations") }

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    // Arsip: ZIP (bersandi), 7z/TAR/GZ/BZ2/XZ, RAR v4
    implementation("net.lingala.zip4j:zip4j:2.11.5")
    implementation("org.apache.commons:commons-compress:1.27.1")
    implementation("org.tukaani:xz:1.10")
    implementation("com.github.junrar:junrar:7.5.5")
    // PY-Hide: enkripsi (Google Tink) + sidik jari
    implementation("com.google.crypto.tink:tink-android:1.15.0")
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.fragment:fragment-ktx:1.8.5")
    // Penampil video bawaan
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-ui:1.5.1")
    // Pemindai QR: kamera (CameraX) + dekode/pembuat kode (ZXing), semuanya offline
    implementation("androidx.camera:camera-camera2:1.4.1")
    implementation("androidx.camera:camera-lifecycle:1.4.1")
    implementation("androidx.camera:camera-view:1.4.1")
    implementation("com.google.zxing:core:3.5.3")
}
