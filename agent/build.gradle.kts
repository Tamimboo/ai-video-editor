plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.aivideoeditor.agent"
    compileSdk = 36

    defaultConfig {
        minSdk = 26
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(project(":core-timeline"))
    testImplementation(libs.junit)
}
