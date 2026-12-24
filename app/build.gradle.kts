plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.pocketledger"
    compileSdk = 37
    compileSdkMinor = 1

    defaultConfig {
        applicationId = "com.pocketledger"
        minSdk = 26
        targetSdk = 37
        versionCode = 5
        versionName = "0.2.3"
    }

    bundle {
        language { enableSplit = false }
    }

    buildTypes {
        release {
            // Keep the signed distribution separate from existing development ledgers.
            applicationIdSuffix = ".app"
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.material3)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material.icons)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling.preview)
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
