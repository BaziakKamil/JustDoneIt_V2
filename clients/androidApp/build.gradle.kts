import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import java.net.URI
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.roborazzi)
}

fun String.escapeForBuildConfig(): String =
    replace("\\", "\\\\").replace("\"", "\\\"")

val debugApiBaseUrl = providers.gradleProperty("justdoneit.debugApiBaseUrl")
    .orElse("http://10.0.2.2:8080/api/v1")
    .get()
    .trim()
val parsedDebugUri = runCatching { URI(debugApiBaseUrl) }.getOrNull()
require(
    parsedDebugUri != null &&
        (parsedDebugUri.scheme.equals("http", ignoreCase = true) ||
            parsedDebugUri.scheme.equals("https", ignoreCase = true)) &&
        !parsedDebugUri.host.isNullOrBlank() &&
        parsedDebugUri.userInfo == null &&
        parsedDebugUri.query == null &&
        parsedDebugUri.fragment == null
) {
    "justdoneit.debugApiBaseUrl must be a valid http(s):// URL without credentials, query, or fragment"
}

val releaseApiBaseUrl = providers.gradleProperty("justdoneit.releaseApiBaseUrl")
    .orElse("https://api.justdoneit.pl/api/v1")
    .get()
    .trim()

val parsedReleaseUri = runCatching { URI(releaseApiBaseUrl) }.getOrNull()
require(
    parsedReleaseUri != null &&
        parsedReleaseUri.scheme.equals("https", ignoreCase = true) &&
        !parsedReleaseUri.host.isNullOrBlank() &&
        parsedReleaseUri.userInfo == null &&
        parsedReleaseUri.query == null &&
        parsedReleaseUri.fragment == null
) {
    "justdoneit.releaseApiBaseUrl must be a valid https:// URL without credentials, query, or fragment"
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
    }
}

dependencies {
    implementation(project(":shared"))

    implementation(libs.androidx.activity.compose)
    implementation(libs.compose.foundation)
    implementation(libs.koin.android)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.tink.android)
    implementation(libs.kotlinx.serialization.json)

    implementation(libs.compose.uiToolingPreview)
    debugImplementation(libs.compose.uiTooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    testImplementation(libs.kotlin.test.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.compose.material3)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi.core)
    testImplementation(libs.roborazzi.compose)
}

android {
    namespace = "pl.kamilbaziak.justdoneit"
    compileSdk {
        version = release(libs.versions.android.compileSdk.get().toInt()) {
            minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt()
        }
    }

    defaultConfig {
        applicationId = "pl.kamilbaziak.justdoneit"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 1
        versionName = "1.0"
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    buildTypes {
        debug {
            isMinifyEnabled = false
            isShrinkResources = false
            isDebuggable = true
            buildConfigField("String", "API_BASE_URL", "\"${debugApiBaseUrl.escapeForBuildConfig()}\"")
            buildConfigField("boolean", "ALLOW_CLEARTEXT_HTTP", "true")
            buildConfigField("boolean", "ENABLE_LOGGING", "true")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            isDebuggable = false
            buildConfigField("String", "API_BASE_URL", "\"${releaseApiBaseUrl.escapeForBuildConfig()}\"")
            buildConfigField("boolean", "ALLOW_CLEARTEXT_HTTP", "false")
            buildConfigField("boolean", "ENABLE_LOGGING", "false")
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
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            isReturnDefaultValues = true
        }
    }
}

roborazzi {
    outputDir.set(layout.projectDirectory.dir("src/test/screenshots"))
    @OptIn(ExperimentalRoborazziApi::class)
    compare {
        outputDir.set(layout.buildDirectory.dir("outputs/roborazzi"))
    }
}
