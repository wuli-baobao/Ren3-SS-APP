import java.util.Calendar

// 版本号规则：versionName 固定 2.0.1；versionCode = 编译当天日期(YYMMDD)
// 例：2026-12-22 编译 -> 261222。同一自然年内逐日递增，跨年也递增(271231 -> 280101)，
// 保证新包可以覆盖安装旧包。
val buildDate = Calendar.getInstance()
val buildVersionCode = (buildDate.get(Calendar.YEAR) % 100) * 10000 +
    (buildDate.get(Calendar.MONTH) + 1) * 100 +
    buildDate.get(Calendar.DAY_OF_MONTH)

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.ren3.ss"
    compileSdk = 34
    buildToolsVersion = "33.0.1"

    defaultConfig {
        applicationId = "com.ren3.ss"
        minSdk = 24
        targetSdk = 34
        versionCode = buildVersionCode
        versionName = "2.0.1"
    }

    signingConfigs {
        create("release") {
            storeFile = file("../keystore.jks")
            storePassword = "wuli"
            keyAlias = "wuli"
            keyPassword = "wuli"
        }
    }

    buildTypes {
        release {
            // 正式签名：固定用工程里的 keystore.jks，升级时可覆盖安装
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = false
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
    }

    composeOptions {
        kotlinCompilerExtensionVersion = "1.4.8"
    }

    packagingOptions {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2023.06.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.10.1")
    implementation("androidx.activity:activity-compose:1.7.2")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")
}
