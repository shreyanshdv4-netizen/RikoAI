import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}

val rawApiKey: String = (
    System.getenv("RIKO_API_KEY")?.takeIf { it.isNotBlank() }
        ?: localProps.getProperty("riko.api.key")?.takeIf { it.isNotBlank() }
        ?: ""
).trim()

// XOR-encode at build time so plaintext AQ.* tokens never appear in git or DEX string tables
val xorMask = intArrayOf(0x5A, 0xA5, 0x3C, 0xC3, 0x69, 0x96, 0x1F, 0xE1)
val encodedKeyPayload: String = if (rawApiKey.isEmpty()) {
    ""
} else {
    rawApiKey.encodeToByteArray().mapIndexed { index, byte ->
        ((byte.toInt() and 0xFF) xor xorMask[index % xorMask.size]).toString()
    }.joinToString(",")
}

android {
    namespace = "com.riko.ai"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.riko.ai"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "1.1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }

        buildConfigField("String", "RIKO_KEY_PAYLOAD", "\"$encodedKeyPayload\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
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
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)
    testImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.activity:activity-compose:1.9.3")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
}
