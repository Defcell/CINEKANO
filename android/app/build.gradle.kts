import java.net.URI
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val updateRepository = providers.gradleProperty("cinekanoUpdateRepository")
    .orElse("Defcell/CINEKANO").get()
require(updateRepository.isEmpty() || updateRepository.matches(Regex("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+"))) {
    "Invalid cinekanoUpdateRepository"
}

val metadataEndpoint = providers.gradleProperty("cinekanoMetadataEndpoint").orElse("").get()
if (metadataEndpoint.isNotBlank()) {
    val endpoint = URI(metadataEndpoint)
    require(endpoint.scheme == "https" && !endpoint.host.isNullOrBlank() &&
        endpoint.userInfo == null && endpoint.query == null && endpoint.fragment == null &&
        endpoint.port in listOf(-1, 443)) { "Invalid cinekanoMetadataEndpoint" }
}

val privateDir = file("${System.getProperty("user.home")}/.config/cinekano")
fun readProperties(name: String): Properties = Properties().apply {
    val propertiesFile = privateDir.resolve(name)
    if (propertiesFile.isFile) propertiesFile.inputStream().use(::load)
}

fun javaString(value: String): String =
    "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"")
        .replace("\r", "\\r").replace("\n", "\\n") + "\""

val signing = readProperties("signing-v2.properties")
val publicBuild = providers.gradleProperty("cinekanoPublicBuild").orElse("false").map(String::toBoolean).get()
val metadata = if (publicBuild) Properties() else readProperties("metadata.properties")

android {
    namespace = "app.cinekano"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    buildToolsVersion = "37.0.0"

    signingConfigs {
        create("cinekano") {
            signing.getProperty("storeFile")?.let { storeFile = file(it) }
            storePassword = signing.getProperty("storePassword")
            keyAlias = signing.getProperty("keyAlias")
            keyPassword = signing.getProperty("keyPassword")
        }
    }

    defaultConfig {
        applicationId = "app.cinekano"
        minSdk = 33
        targetSdk = 37
        versionCode = 39
        versionName = "2.2.2"
        ndk.abiFilters += setOf("armeabi-v7a", "arm64-v8a")
        manifestPlaceholders["appLabel"] = "CINEKANO"
        buildConfigField("boolean", "STUDIO", "false")
        buildConfigField("String", "CINEKANO_TMDB_KEY", javaString(metadata.getProperty("tmdbKey", "")))
        buildConfigField("String", "CINEKANO_WATCHMODE_KEY", javaString(metadata.getProperty("watchmodeKey", "")))
        buildConfigField("String", "UPDATE_REPOSITORY", javaString(updateRepository))
        buildConfigField("String", "METADATA_ENDPOINT", javaString(metadataEndpoint))
    }

    flavorDimensions += "device"
    productFlavors {
        create("smartphone") {
            dimension = "device"
            manifestPlaceholders["orientation"] = "unspecified"
        }
        create("tv") {
            dimension = "device"
            applicationIdSuffix = ".tv"
            minSdk = 25
            manifestPlaceholders["orientation"] = "landscape"
        }
    }

    buildFeatures {
        buildConfig = true
        compose = true
    }

    buildTypes {
        getByName("release") {
            signingConfig = signingConfigs.getByName("cinekano")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    lint { abortOnError = true }
}

dependencies {
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")
    implementation(project(":core"))
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation(platform("androidx.compose:compose-bom:2025.10.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.9.4")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("com.airbnb.android:lottie:6.7.1")
    implementation("androidx.media3:media3-exoplayer:1.11.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.11.1")
    implementation("androidx.media3:media3-exoplayer-dash:1.11.1")
    implementation("androidx.media3:media3-ui:1.11.1")
    implementation("com.google.mlkit:translate:17.0.3")
    implementation("com.google.mlkit:language-id:17.0.6")
}
