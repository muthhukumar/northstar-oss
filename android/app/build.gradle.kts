import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.google.services) apply false
}

// "firebase" signs in and syncs. "demo" is in memory with sample data, installed beside the real app.
val backend = (project.findProperty("backend") as String?) ?: "firebase"
val isDemo = backend == "demo"
if (!isDemo) apply(plugin = "com.google.gms.google-services")

// Version is read by the Sefira publisher and bumps on APK builds. -PnoBump skips the bump.
val versionPropertiesFile = rootProject.file("version.properties")
val versionProps = Properties().apply { versionPropertiesFile.inputStream().use { load(it) } }
fun versionInt(key: String) = versionProps.getProperty(key).trim().toInt()
val isApkBuild = gradle.startParameter.taskNames.any { task ->
    task.lowercase().let { "assemble" in it || "bundle" in it || "package" in it }
}
// CI (release-apk.yml) passes VERSION_CODE / VERSION_NAME; local builds bump version.properties.
val ciVersionCode = System.getenv("VERSION_CODE")?.toIntOrNull()
val ciVersionName = System.getenv("VERSION_NAME")?.takeIf { it.isNotBlank() }
val bump = isApkBuild && !project.hasProperty("noBump") && ciVersionCode == null
val resolvedVersionCode = ciVersionCode ?: (versionInt("versionCode") + if (bump) 1 else 0)
val resolvedPatch = versionInt("versionPatch") + if (bump) 1 else 0
val resolvedVersionName = ciVersionName ?: "${versionInt("versionMajor")}.${versionInt("versionMinor")}.$resolvedPatch"
if (bump) {
    versionProps.setProperty("versionCode", resolvedVersionCode.toString())
    versionProps.setProperty("versionPatch", resolvedPatch.toString())
    versionPropertiesFile.outputStream().use { versionProps.store(it, "APK version, bumped on APK builds") }
}

// Release signing comes from the git-ignored keystore.properties.
val keystoreProps = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

android {
    namespace = "com.muthukumar.northstar"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.muthukumar.northstar" + if (isDemo) ".demo" else ""
        minSdk = 26
        targetSdk = 36
        versionCode = resolvedVersionCode
        versionName = resolvedVersionName
        buildConfigField("String", "BACKEND", "\"$backend\"")
        resValue("string", "app_name", if (isDemo) "Northstar Demo" else "Northstar")
        resValue("string", "package_name", "com.muthukumar.northstar" + if (isDemo) ".demo" else "")
    }

    signingConfigs {
        create("release") {
            storeFile = keystoreProps.getProperty("storeFile")?.let { rootProject.file(it) }
            storePassword = keystoreProps.getProperty("storePassword")
            keyAlias = keystoreProps.getProperty("keyAlias")
            keyPassword = keystoreProps.getProperty("keyPassword")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
        resValues = true
    }
}

dependencies {
    implementation(project(":core:design"))
    implementation(project(":core:data"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.material3)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.serialization.json)
    debugImplementation(libs.androidx.compose.ui.tooling)
    testImplementation(libs.junit)
}
