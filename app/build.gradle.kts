import java.util.Properties
import java.util.zip.ZipFile

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("androidx.baselineprofile")
}

android {
    namespace = "moe.nikableh.sift"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "moe.nikableh.sift"
        minSdk = 30
        targetSdk = 37
        versionCode = 12
        versionName = "0.11.1"
    }
    signingConfigs {
        // The release workflow sets these from repository secrets, see docs/RELEASING.md
        val keystore = providers.environmentVariable("SIFT_KEYSTORE_FILE").orNull
        if (keystore != null) {
            create("release") {
                storeFile = file(keystore)
                storePassword = providers.environmentVariable("SIFT_KEYSTORE_PASSWORD").get()
                keyAlias = providers.environmentVariable("SIFT_KEY_ALIAS").get()
                // A PKCS12 keystore has one password for the store and the key
                keyPassword = storePassword
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            // Without the production key, keep the debug key so a release build installs over
            // earlier builds made on this PC
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }
    dependenciesInfo {
        // F-Droid rejects this block in APKs because only Google can decrypt it. Play reads it
        // from the bundle, so that one keeps it
        includeInApk = false
    }
    buildFeatures {
        compose = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

baselineProfile {
    // One profile for every variant, kept in src/main/generated/baselineProfiles. A release build
    // reads the committed file and never needs a device
    mergeIntoMain = true
    saveInSrc = true
    automaticGenerationDuringBuild = false
}

// On API 37, adb install compiled nothing from assets/dexopt/baseline.prof but did compile from
// assets/art-profile/baseline.prof in ART's own format. AGP already writes that format into the dex
// metadata it makes for its own installs
abstract class EmbedArtProfile : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val dexMetadata: DirectoryProperty

    @get:OutputDirectory
    abstract val output: DirectoryProperty

    @TaskAction
    fun embed() {
        val dir = dexMetadata.get().asFile
        val map = Properties()
        dir.resolve("dex-metadata-map.properties").reader().use(map::load)
        // Keys are API levels, the highest one holds the newest profile format
        val newest = map.stringPropertyNames().maxByOrNull { it.toInt() }
            ?: throw GradleException("No dex metadata in $dir")
        val dm = dir.resolve(map.getProperty(newest))
        val out = output.get().asFile.resolve("art-profile")
        out.deleteRecursively()
        out.mkdirs()
        ZipFile(dm).use { zip ->
            val entry = zip.getEntry("primary.prof") ?: throw GradleException("No primary.prof in $dm")
            zip.getInputStream(entry).use { input ->
                out.resolve("baseline.prof").outputStream().use { input.copyTo(it) }
            }
        }
    }
}

androidComponents {
    onVariants(selector().withBuildType("release")) { variant ->
        val name = variant.name.replaceFirstChar { it.uppercase() }
        val embed = tasks.register<EmbedArtProfile>("embed${name}ArtProfile") {
            // AGP has no public artifact for this folder, so a renamed task or path fails the build
            dexMetadata.set(layout.buildDirectory.dir("intermediates/dex_metadata_directory/${variant.name}/compile${name}ArtProfile"))
            dependsOn("compile${name}ArtProfile")
        }
        variant.sources.assets!!.addGeneratedSourceDirectory(embed, EmbedArtProfile::output)
    }
}

kotlin {
    compilerOptions {
        optIn.addAll(
            "androidx.compose.material3.ExperimentalMaterial3Api",
            "androidx.compose.material3.ExperimentalMaterial3ExpressiveApi",
        )
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    // Material 3 Expressive components ship in 1.5, the BOM still pins 1.4
    implementation("androidx.compose.material3:material3:1.5.0-rc01")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.core:core-splashscreen:1.2.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.0")
    implementation("io.coil-kt.coil3:coil-compose:3.6.3")
    implementation("io.coil-kt.coil3:coil-video:3.6.3")
    implementation("androidx.media3:media3-exoplayer:1.11.1")
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    baselineProfile(project(":baselineprofile"))
}
