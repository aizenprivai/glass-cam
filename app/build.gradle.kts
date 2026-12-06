import java.net.URI
import java.security.MessageDigest

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.roborazzi)
}

android {
    namespace = "io.github.aizenprivai.glasscam"
    compileSdk = libs.versions.compile.sdk.get().toInt()

    defaultConfig {
        applicationId = "io.github.aizenprivai.glasscam"
        minSdk = libs.versions.min.sdk.get().toInt()
        targetSdk = libs.versions.target.sdk.get().toInt()
        versionCode = 6
        versionName = "0.2.0"
    }

    // Release signing key. It is never committed: the Release workflow writes it from the
    // GLASSCAM_KEYSTORE_BASE64 secret and passes its path and GLASSCAM_KEYSTORE_PASSWORD here.
    // Every release is signed with this same key, so a new version installs over the old one.
    // Without these variables, local release builds fall back to the debug key.
    val keystoreFile = System.getenv("GLASSCAM_KEYSTORE_FILE").orEmpty()
    val keystorePassword = System.getenv("GLASSCAM_KEYSTORE_PASSWORD").orEmpty()
    val hasReleaseKey = keystoreFile.isNotEmpty() && keystorePassword.isNotEmpty()
    signingConfigs {
        create("release") {
            if (hasReleaseKey) storeFile = file(keystoreFile)
            storeType = "pkcs12"
            storePassword = keystorePassword
            keyAlias = "glasscam"
            keyPassword = keystorePassword
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            // Phones (arm64) and the emulator (x86_64); drops LiteRT's other native libraries.
            ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName(if (hasReleaseKey) "release" else "debug")
            ndk { abiFilters += listOf("arm64-v8a") }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    androidResources {
        noCompress += "tflite"
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.fragment)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.camerax.core)
    implementation(libs.camerax.camera2)
    implementation(libs.camerax.lifecycle)
    implementation(libs.camerax.video)
    implementation(libs.camerax.view)
    implementation(libs.camerax.extensions)

    implementation(libs.datastore.preferences)
    implementation(libs.haze)
    implementation(libs.litert) {
        // LiteRT pulls in Google Play's model-delivery module, which brings Play Services,
        // WorkManager and extra permissions (boot, foreground service, network state). Glass Cam
        // ships its model inside the APK, so none of it is needed, and WorkManager's startup
        // initializer crashed release builds at launch.
        exclude(group = "com.google.android.play")
        exclude(group = "com.google.android.gms")
    }
    // GPU delegate for the depth model (Mali/Adreno via OpenCL or OpenGL); falls back to the CPU.
    implementation(libs.litert.gpu) {
        exclude(group = "com.google.android.play")
        exclude(group = "com.google.android.gms")
    }

    testImplementation(libs.junit4)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
}

/**
 * Downloads the Depth Anything v2 Small LiteRT model (litert-community, Apache-2.0) into
 * generated assets and checks its SHA-256. The file is not committed. Build with
 * -PskipDepthModel to leave it out: portrait mode then reports the model as missing.
 */
abstract class DownloadDepthModel : DefaultTask() {
    @get:Input abstract val url: Property<String>
    @get:Input abstract val sha256: Property<String>
    @get:Input abstract val fileName: Property<String>
    @get:OutputDirectory abstract val outputDir: DirectoryProperty

    @TaskAction
    fun download() {
        val target = outputDir.file("depth/${fileName.get()}").get().asFile
        target.parentFile.mkdirs()
        if (target.exists() && digest(target) == sha256.get()) return
        val tmp = File(target.parentFile, target.name + ".part")
        URI(url.get()).toURL().openStream().use { input -> tmp.outputStream().use { input.copyTo(it) } }
        val actual = digest(tmp)
        if (actual != sha256.get()) {
            tmp.delete()
            throw GradleException("Depth model checksum mismatch: $actual")
        }
        tmp.renameTo(target)
    }

    private fun digest(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(1 shl 16)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}

val depthModel = tasks.register<DownloadDepthModel>("downloadDepthModel") {
    url.set(
        "https://huggingface.co/litert-community/depth-anything-v2-small/resolve/main/" +
            "tflite/depth_anything_v2_small_wi8_afp32.tflite",
    )
    sha256.set("f74509422e4a9270a354b249a9193abdd4903354be63701262238a7f4b869611")
    fileName.set("depth_anything_v2_small_wi8_afp32.tflite")
    outputDir.set(layout.buildDirectory.dir("generated/depthModel"))
}

if (!providers.gradleProperty("skipDepthModel").isPresent) {
    androidComponents {
        onVariants { variant ->
            variant.sources.assets?.addGeneratedSourceDirectory(depthModel, DownloadDepthModel::outputDir)
        }
    }
}
