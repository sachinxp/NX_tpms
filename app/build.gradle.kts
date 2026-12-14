import java.security.MessageDigest
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.hilt)
    alias(libs.plugins.ksp)
}

// ---- Version comes from <root>/version.properties (VERSION_CODE only). release.bat bumps it. ----
val versionProps = Properties().apply {
    rootProject.file("version.properties").inputStream().use { load(it) }
}
val appVersionCode: Int = versionProps.getProperty("VERSION_CODE").trim().toInt()
val appVersionName: String = "1." + appVersionCode.toString().padStart(2, '0')   // 6 -> 1.06

android {
    namespace = "com.example.treel_tpms"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.example.nx_tpms"
        minSdk = 26
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersionName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("release") {
            // Real key: put keystore.properties in the project root (storeFile, storePassword, keyAlias, keyPassword).
            // Without it, release builds are signed with the debug key so they stay update-compatible
            // with the debug-signed builds already installed.
            val ksFile = rootProject.file("keystore.properties")
            if (ksFile.exists()) {
                val p = Properties().apply { ksFile.inputStream().use { load(it) } }
                storeFile = rootProject.file(p.getProperty("storeFile"))
                storePassword = p.getProperty("storePassword")
                keyAlias = p.getProperty("keyAlias")
                keyPassword = p.getProperty("keyPassword")
            } else {
                initWith(getByName("debug"))
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = false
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
    }
    ksp {
        arg("dagger.fastInit", "enabled")
        arg("dagger.hilt.android.internal.disableAndroidSuperclassValidation", "true")
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    
    // Navigation
    implementation(libs.androidx.navigation.compose)
    
    // Hilt
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)
    
    // Room
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    
    // DataStore
    implementation(libs.androidx.datastore.preferences)
    
    // USB serial (ESP32 BLE adapter on head units without Bluetooth)
    implementation("com.github.mik3y:usb-serial-for-android:3.8.1")

    // Charts
    implementation(libs.vico.compose.m3)

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}

// ---- ./gradlew publishRelease : build the signed APK and publish it into <root>/Release ----
tasks.register("publishRelease") {
    group = "release"
    description = "Builds the signed release APK, copies it to Release/NX_TPMS_V<ver>.apk and writes Release/latest.json"
    dependsOn("assembleRelease")
    doLast {
        val outDir = layout.buildDirectory.dir("outputs/apk/release").get().asFile
        val built = outDir.listFiles { f -> f.extension == "apk" }?.maxByOrNull { it.lastModified() }
            ?: throw GradleException("No release APK found in $outDir")
        val relDir = rootProject.file("Release").apply { mkdirs() }
        val target = File(relDir, "NX_TPMS_V$appVersionName.apk")
        built.copyTo(target, overwrite = true)

        val sha = MessageDigest.getInstance("SHA-256").digest(target.readBytes())
            .joinToString("") { "%02x".format(it) }
        val notes = (System.getenv("RELEASE_NOTES") ?: "")
            .replace("\\", "\\\\").replace("\"", "\\\"").replace("\r", "").replace("\n", "\\n")
        File(relDir, "latest.json").writeText(
            "{\n" +
            "  \"versionCode\": $appVersionCode,\n" +
            "  \"versionName\": \"$appVersionName\",\n" +
            "  \"apk\": \"${target.name}\",\n" +
            "  \"sha256\": \"$sha\",\n" +
            "  \"notes\": \"$notes\"\n" +
            "}\n"
        )

        // keep only the 3 newest APKs in the repository
        relDir.listFiles { f -> f.name.startsWith("NX_TPMS_V") && f.extension == "apk" }
            ?.sortedByDescending { it.lastModified() }?.drop(3)?.forEach { it.delete() }

        println("Published ${target.name} (${target.length() / 1024} KB) sha256=$sha")
    }
}
