plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.lampa.nativeapp.tv"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.lampa.nativeapp.tv"
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0-beta1"
    }

    val ksPath = System.getenv("LAMPA_KEYSTORE_PATH")
    val ksPass = System.getenv("LAMPA_KEYSTORE_PASSWORD")
    val ksAlias = System.getenv("LAMPA_KEYSTORE_ALIAS")
    val ksKeyPass = System.getenv("LAMPA_KEY_PASSWORD") ?: System.getenv("LAMPA_KEYSTORE_PASSWORD")
    val hasPersistentKeystore = !ksPath.isNullOrBlank() &&
        !ksPass.isNullOrBlank() &&
        !ksAlias.isNullOrBlank() &&
        !ksKeyPass.isNullOrBlank() &&
        file(ksPath).exists()

    signingConfigs {
        if (hasPersistentKeystore) {
            create("lampaPersistent") {
                storeFile = file(ksPath)
                storePassword = ksPass
                keyAlias = ksAlias
                keyPassword = ksKeyPass
            }
        }
    }

    buildTypes {
        debug {
            if (hasPersistentKeystore) {
                signingConfig = signingConfigs.getByName("lampaPersistent")
            }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            if (hasPersistentKeystore) {
                signingConfig = signingConfigs.getByName("lampaPersistent")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs += listOf(
            "-opt-in=androidx.tv.material3.ExperimentalTvMaterial3Api",
            "-opt-in=androidx.compose.foundation.layout.ExperimentalLayoutApi"
        )
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
}

dependencies {
    implementation(project(":core"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.tv.material)
    implementation(libs.androidx.tvprovider)

    implementation(libs.coil.compose)
    debugImplementation(libs.androidx.ui.tooling)
}
