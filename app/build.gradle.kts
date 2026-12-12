import java.io.File
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.hilt.android)
    alias(libs.plugins.ksp)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.roborazzi)
}

// The debug/PR build must never require signing credentials.
// Read local values only when the file exists; blank/partial values are not sufficient.
val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties =
    Properties().apply {
        if (keystorePropertiesFile.isFile) {
            keystorePropertiesFile.inputStream().use { load(it) }
        }
    }

val localProperties =
    Properties().apply {
        val localPropertiesFile = rootProject.file("local.properties")
        if (localPropertiesFile.isFile) {
            localPropertiesFile.inputStream().use { load(it) }
        }
    }

fun loadDotEnv(file: File): Map<String, String> {
    if (!file.isFile) return emptyMap()
    return buildMap {
        file.forEachLine { rawLine ->
            val line = rawLine.trim().removePrefix("export ").trim()
            if (line.isEmpty() || line.startsWith("#")) return@forEachLine
            val separatorIndex = line.indexOf('=')
            if (separatorIndex <= 0) return@forEachLine
            val key = line.substring(0, separatorIndex).trim()
            val rawValue = line.substring(separatorIndex + 1).trim()
            val value =
                if (
                    rawValue.length >= 2 &&
                    (
                        (rawValue.startsWith("\"") && rawValue.endsWith("\"")) ||
                            (rawValue.startsWith("'") && rawValue.endsWith("'"))
                    )
                ) {
                    rawValue.substring(1, rawValue.length - 1)
                } else {
                    rawValue
                }
            if (key.isNotEmpty() && value.isNotEmpty()) {
                put(key, value)
            }
        }
    }
}

val dotEnvValues = loadDotEnv(rootProject.file(".env"))

fun runtimeConfigValue(
    propertyName: String,
    environmentName: String,
): String =
    (
        localProperties.getProperty(propertyName)?.takeIf { it.isNotBlank() }
            ?: providers.gradleProperty(propertyName).orNull?.takeIf { it.isNotBlank() }
            ?: System.getenv(environmentName)?.takeIf { it.isNotBlank() }
            ?: dotEnvValues[propertyName]
    )?.trim()
        .orEmpty()

fun asBuildConfigString(value: String): String = "\"${value.replace("\\", "\\\\").replace("\"", "\\\"")}\""

fun signingValue(
    propertyName: String,
    environmentName: String,
): String? =
    (keystoreProperties.getProperty(propertyName) ?: System.getenv(environmentName))
        ?.takeIf { it.isNotBlank() }

val releaseSigningValues =
    mapOf(
        "storeFile" to signingValue("storeFile", "FRIDGEWISE_KEYSTORE_PATH"),
        "storePassword" to signingValue("storePassword", "FRIDGEWISE_KEYSTORE_PASSWORD"),
        "keyAlias" to signingValue("keyAlias", "FRIDGEWISE_KEY_ALIAS"),
        "keyPassword" to signingValue("keyPassword", "FRIDGEWISE_KEY_PASSWORD"),
    )
val hasReleaseKeystore = releaseSigningValues.values.all { it != null }
val hasPartialReleaseCredentials = releaseSigningValues.values.any { it != null } && !hasReleaseKeystore
if (hasPartialReleaseCredentials) {
    logger.warn("Incomplete FridgeWise release signing configuration; release remains unsigned.")
}

android {
    namespace = "com.fridgewise.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.fridgewise.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        val apiBaseUrl =
            (
                providers.gradleProperty("FRIDGEWISE_API_BASE_URL").orNull?.takeIf { it.isNotBlank() }
                    ?: runtimeConfigValue("FRIDGEWISE_API_BASE_URL", "FRIDGEWISE_API_BASE_URL")
                        .ifBlank { runtimeConfigValue("api.baseUrl", "FRIDGEWISE_API_BASE_URL") }
            ).trim().ifBlank { "http://10.0.2.2:3000/api/v1/" }
        buildConfigField("String", "API_BASE_URL", asBuildConfigString(apiBaseUrl))
        val supabaseUrl =
            runtimeConfigValue("SUPABASE_URL", "SUPABASE_URL")
                .ifBlank { runtimeConfigValue("supabase.url", "SUPABASE_URL") }
        buildConfigField(
            "String",
            "SUPABASE_URL",
            asBuildConfigString(supabaseUrl),
        )
        val supabasePublicKey =
            runtimeConfigValue("SUPABASE_PUBLISHABLE_KEY", "SUPABASE_PUBLISHABLE_KEY")
                .ifBlank { runtimeConfigValue("SUPABASE_ANON_KEY", "SUPABASE_ANON_KEY") }
                .ifBlank { runtimeConfigValue("supabase.anonKey", "SUPABASE_ANON_KEY") }
        buildConfigField(
            "String",
            "SUPABASE_PUBLISHABLE_KEY",
            asBuildConfigString(supabasePublicKey),
        )
    }

    signingConfigs {
        if (hasReleaseKeystore) {
            create("release") {
                storeFile = rootProject.file(requireNotNull(releaseSigningValues["storeFile"]))
                storePassword = requireNotNull(releaseSigningValues["storePassword"])
                keyAlias = requireNotNull(releaseSigningValues["keyAlias"])
                keyPassword = requireNotNull(releaseSigningValues["keyPassword"])
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            if (hasReleaseKeystore) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.isIncludeAndroidResources = true
    }
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.core)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.hilt.android)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.kotlinx.serialization)
    implementation(platform(libs.supabase.bom))
    implementation(libs.supabase.auth)
    implementation(libs.supabase.postgrest)
    implementation(libs.supabase.storage)
    implementation(libs.androidx.exifinterface)
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.ktor.client.android)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.ktor3)
    ksp(libs.hilt.compiler)

    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.ktor.client.mock)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit.rule)
    testImplementation(libs.androidx.ui.test.junit4)

    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
}
