plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "io.github.hjwon06.stockchart"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.hjwon06.stockchart"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
    }

    buildTypes {
        // CI 화면 캡처가 adb 로 두 액티비티를 직접 여는 것은 debug 만. release 는 밖에서 못 연다
        debug {
            manifestPlaceholders["debugExported"] = "true"
        }
        release {
            isMinifyEnabled = false
            manifestPlaceholders["debugExported"] = "false"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation(project(":core"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.recyclerview)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.kotlinx.coroutines.android)
}
