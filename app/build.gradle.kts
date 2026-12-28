plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.aivideoeditor.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.aivideoeditor.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
    }

    signingConfigs {
        getByName("debug") {
            val keystoreFile = file("debug.keystore")
            val storePasswordEnv = System.getenv("DEBUG_KEYSTORE_PASSWORD")
            val keyAliasEnv = System.getenv("DEBUG_KEY_ALIAS")
            val keyPasswordEnv = System.getenv("DEBUG_KEY_PASSWORD")
            if (keystoreFile.exists() &&
                !storePasswordEnv.isNullOrEmpty() &&
                !keyAliasEnv.isNullOrEmpty() &&
                !keyPasswordEnv.isNullOrEmpty()
            ) {
                storeFile = keystoreFile
                storePassword = storePasswordEnv
                keyAlias = keyAliasEnv
                keyPassword = keyPasswordEnv
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(project(":core-timeline"))
    implementation(project(":media"))
    implementation(project(":analysis"))
    implementation(project(":agent"))
    implementation(project(":models"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.transformer)
    implementation(libs.androidx.media3.effect)
    implementation(libs.androidx.media3.common)
    implementation(libs.androidx.media3.ui)
    implementation(libs.androidx.room.runtime)
    ksp(libs.androidx.room.compiler)

    debugImplementation(libs.androidx.compose.ui.tooling)
    testImplementation(libs.junit)
}
