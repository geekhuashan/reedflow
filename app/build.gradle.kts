import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val localKeystorePropsFile = rootProject.file(".private/android-keystore/keystore.properties")
val localKeystoreProps = Properties().apply {
    if (localKeystorePropsFile.isFile) {
        localKeystorePropsFile.inputStream().use(::load)
    }
}

fun signingProp(propName: String, envName: String): String? =
    localKeystoreProps.getProperty(propName)?.takeIf { it.isNotBlank() }
        ?: System.getenv(envName)?.takeIf { it.isNotBlank() }

android {
    namespace = "app.huashan.reedflow"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.huashan.reedflow"
        minSdk = 26
        targetSdk = 35
        versionCode = 17
        versionName = "0.1-beta.17"

        buildConfigField("String", "GITHUB_REPO", "\"geekhuashan/reedflow\"")

        vectorDrawables {
            useSupportLibrary = true
        }
    }

    flavorDimensions += "channel"
    productFlavors {
        create("github") {
            dimension = "channel"
            buildConfigField("boolean", "ENABLE_SELF_UPDATE", "true")
            ndk {
                abiFilters += "arm64-v8a"
            }
        }
        create("play") {
            dimension = "channel"
            buildConfigField("boolean", "ENABLE_SELF_UPDATE", "false")
        }
    }

    val uploadStorePath = signingProp("storeFile", "REEDFLOW_UPLOAD_STORE_FILE")
    val uploadStoreSecret = signingProp("storeSecret", "REEDFLOW_UPLOAD_STORE_SECRET")
    val uploadKeyAlias = signingProp("keyAlias", "REEDFLOW_UPLOAD_KEY_ALIAS")
    val uploadKeySecret = signingProp("keySecret", "REEDFLOW_UPLOAD_KEY_SECRET")
    val hasUploadSigning = !uploadStorePath.isNullOrBlank() &&
        !uploadStoreSecret.isNullOrBlank() &&
        !uploadKeyAlias.isNullOrBlank() &&
        !uploadKeySecret.isNullOrBlank()

    signingConfigs {
        if (hasUploadSigning) {
            create("release") {
                storeFile = rootProject.file(requireNotNull(uploadStorePath))
                storePassword = uploadStoreSecret
                keyAlias = uploadKeyAlias
                keyPassword = uploadKeySecret
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            if (hasUploadSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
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
        unitTests.isReturnDefaultValues = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.okhttp)
    implementation(libs.androidx.work.runtime.ktx)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.test.json)
    testImplementation(libs.test.kxml2)
    testImplementation(libs.test.sqlite.jdbc)
}
