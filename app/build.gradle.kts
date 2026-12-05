import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}

fun localProp(key: String): String =
    (localProps.getProperty(key) ?: System.getenv(key.uppercase().replace('.', '_')) ?: "")
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")

val buildTime: ZonedDateTime = ZonedDateTime.now()
val envVersion: String? = System.getenv("BUILD_VERSION")?.trim()?.takeIf { it.all(Char::isDigit) && it.isNotEmpty() }
val buildVersionCode: Int = envVersion?.toIntOrNull()
    ?: buildTime.format(DateTimeFormatter.ofPattern("yyMMddHH")).toInt()
val buildVersionName: String = buildVersionCode.toString()

android {
    namespace = "app.entitled.launcher"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.entitled.launcher"
        minSdk = 29
        targetSdk = 34
        versionCode = buildVersionCode
        versionName = buildVersionName

        buildConfigField("String", "DEFAULT_API_KEY", "\"${localProp("vrsrc.apiKey")}\"")
        buildConfigField("String", "DEFAULT_CLIENT_ID", "\"${localProp("vrsrc.clientId")}\"")
        buildConfigField("String", "DEFAULT_BUILD_SECRET", "\"${localProp("vrsrc.buildSecret")}\"")
    }

    signingConfigs {
        val ksPath = System.getenv("KEYSTORE_FILE")?.takeIf { it.isNotBlank() }
            ?: localProps.getProperty("signing.keystoreFile")?.takeIf { it.isNotBlank() }
        if (!ksPath.isNullOrBlank() && file(ksPath).exists()) {
            create("release") {
                storeFile = file(ksPath)
                storePassword = System.getenv("KEYSTORE_PASSWORD")?.takeIf { it.isNotBlank() }
                    ?: localProps.getProperty("signing.keystorePassword")
                keyAlias = System.getenv("KEY_ALIAS")?.takeIf { it.isNotBlank() }
                    ?: localProps.getProperty("signing.keyAlias")
                keyPassword = System.getenv("KEY_PASSWORD")?.takeIf { it.isNotBlank() }
                    ?: localProps.getProperty("signing.keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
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

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
        jniLibs {
            useLegacyPackaging = true
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.03.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.activity:activity-compose:1.10.1")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.1")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("com.github.omicronapps:7-Zip-JBinding-4Android:Release-16.02-2.03")
}
