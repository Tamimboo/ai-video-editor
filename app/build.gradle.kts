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
        // Step 10: sherpa-onnx AAR ships native libs; keep the APK
        // to the two ARM ABIs our phones use.
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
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
    // Step 10: sherpa-onnx v2.0.4 (Apache 2.0). The AAR is fetched
    // and SHA-256-verified at build time into app/libs (below);
    // never committed to the repo.
    implementation(files("libs/sherpa-onnx-static-link-onnxruntime-2.0.4.aar"))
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


// Step 10: fetch the sherpa-onnx AAR once per checkout and verify
// its SHA-256 against the digest published on the GitHub release
// (k2-fsa/sherpa-onnx v2.0.4, verified 2026-12-28). The AAR is a
// build input only; it is gitignored and never committed. (The
// GitHub integration cannot edit workflow files, so this lives in
// the build script instead of CI YAML.)
val sherpaAar = file("libs/sherpa-onnx-static-link-onnxruntime-2.0.4.aar")
val sherpaSha256 = "0a8a733aeec4da28f0a22375606ee1c7d8b9c7125babd707a9a0d4e3a3975087"
fun sha256Of(target: java.io.File): String {
    val digest = java.security.MessageDigest.getInstance("SHA-256")
    target.inputStream().use { input ->
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
    }
    return digest.digest().joinToString("") { byte ->
        "%02x".format(byte.toInt() and 0xFF)
    }
}
if (!sherpaAar.exists() || sha256Of(sherpaAar) != sherpaSha256) {
    sherpaAar.parentFile.mkdirs()
    var lastError: Exception? = null
    var downloaded = false
    for (attempt in 1..3) {
        try {
            var url = java.net.URI(
                "https://github.com/k2-fsa/sherpa-onnx/releases/download/" +
                    "v2.0.4/sherpa-onnx-static-link-onnxruntime-2.0.4.aar",
            ).toURL()
            var redirects = 0
            while (true) {
                val connection = url.openConnection() as java.net.HttpURLConnection
                connection.instanceFollowRedirects = false
                connection.connectTimeout = 30_000
                connection.readTimeout = 120_000
                connection.setRequestProperty("User-Agent", "ai-video-editor-build")
                val code = connection.responseCode
                if (code in 300..399) {
                    val location = connection.getHeaderField("Location")
                        ?: error("redirect without Location")
                    connection.disconnect()
                    url = java.net.URI(location).toURL()
                    redirects++
                    check(redirects <= 5) { "too many redirects" }
                    continue
                }
                check(code in 200..299) { "AAR download HTTP $code" }
                connection.inputStream.use { input ->
                    sherpaAar.outputStream().use { output -> input.copyTo(output) }
                }
                connection.disconnect()
                break
            }
            downloaded = true
            break
        } catch (e: Exception) {
            lastError = e
            System.err.println("sherpa-onnx AAR download attempt $attempt failed: $e")
        }
    }
    check(downloaded) { "sherpa-onnx AAR download failed: $lastError" }
    val actual = sha256Of(sherpaAar)
    System.err.println("sherpa-onnx AAR size=${sherpaAar.length()} sha256=$actual")
    check(actual == sherpaSha256) {
        "sherpa-onnx AAR checksum mismatch: $actual"
    }
}
