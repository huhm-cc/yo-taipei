import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinSerialization)
}

val apiBase: String = (findProperty("yotaipei.apiBase") as String?)?.trim().orEmpty()
    .ifEmpty { "https://yotaipei.pages.dev" }
val appVersionName: String = (findProperty("yotaipei.versionName") as String?) ?: "1.0.0"
val appVersionCode: Int = (findProperty("yotaipei.versionCode") as String?)?.toIntOrNull() ?: 1

kotlin {
    androidTarget {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        browser {
            commonWebpackConfig {
                outputFileName = "composeApp.js"
            }
        }
        binaries.executable()
    }

    sourceSets {
        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.ui)
            implementation(compose.components.resources)
            implementation("org.jetbrains.compose.material:material-icons-extended:1.7.3")
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.ktor.client.core)
        }
        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
            implementation("androidx.core:core-ktx:1.15.0")
            implementation("androidx.work:work-runtime-ktx:2.10.0")
            implementation("androidx.media3:media3-exoplayer:1.5.1")
            implementation("androidx.media3:media3-exoplayer-hls:1.5.1")
            implementation("androidx.media3:media3-session:1.5.1")
            implementation(libs.kotlinx.coroutines.android)
            implementation(libs.ktor.client.okhttp)
        }
        wasmJsMain.dependencies {
            implementation(libs.ktor.client.js)
            implementation(libs.kotlinx.browser)
        }
    }
}

compose.resources {
    publicResClass = false
    packageOfResClass = "cc.huhm.yotaipei.res"
}

android {
    namespace = "cc.huhm.yotaipei"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "cc.huhm.yotaipei"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = appVersionCode
        versionName = appVersionName
        buildConfigField("String", "API_BASE", "\"$apiBase\"")
        buildConfigField("String", "APP_VERSION", "\"$appVersionName\"")
    }

    buildFeatures {
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "/META-INF/INDEX.LIST"
            excludes += "/META-INF/*.kotlin_module"
        }
    }

    // CI 若提供 keystore（見 .github/workflows/android-apk.yml）就用正式簽章，否則以 debug 金鑰簽章，仍可直接安裝
    val keystorePath = System.getenv("YOTAIPEI_KEYSTORE_PATH")
    val hasReleaseKey = !keystorePath.isNullOrBlank() && file(keystorePath).exists()
    signingConfigs {
        if (hasReleaseKey) {
            create("release") {
                storeFile = file(keystorePath!!)
                storePassword = System.getenv("YOTAIPEI_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("YOTAIPEI_KEY_ALIAS")
                keyPassword = System.getenv("YOTAIPEI_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = if (hasReleaseKey) signingConfigs.getByName("release") else signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}
