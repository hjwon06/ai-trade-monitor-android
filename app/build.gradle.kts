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
        // CI 화면 캡처가 adb 로 두 액티비티를 직접 여는 것은 debug · perf 만. release 는 밖에서 못 연다
        debug {
            manifestPlaceholders["debugExported"] = "true"
            buildConfigField("boolean", "PERF_TOOLS", "true")
        }
        release {
            isMinifyEnabled = false
            manifestPlaceholders["debugExported"] = "false"
            buildConfigField("boolean", "PERF_TOOLS", "false")
        }
        // 성능 측정용: release 최적화 그대로(debuggable 아님) + debug 서명 + adb 로 화면 열기 + 성능 단추
        create("perf") {
            initWith(getByName("release"))
            matchingFallbacks += listOf("release")
            isDebuggable = false
            signingConfig = signingConfigs.getByName("debug")
            manifestPlaceholders["debugExported"] = "true"
            buildConfigField("boolean", "PERF_TOOLS", "true")
        }
    }

    buildFeatures {
        buildConfig = true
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
