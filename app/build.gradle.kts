plugins {
    alias(libs.plugins.android.application)
}

// 放了 app/google-services.json 才啟用 Firebase；沒有時 App 以單機示範版執行
if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
}

android {
    namespace = "com.example.applicationfinal"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.applicationfinal"
        minSdk = 24
        targetSdk = 37
        versionCode = 6
        versionName = "1.5"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // 測試用：./gradlew installDebug -PuseEmulator=true 會連到電腦上的 Firebase 模擬器
        buildConfigField("boolean", "USE_EMULATOR", (project.findProperty("useEmulator") ?: "false").toString())
    }

    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        release {
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(libs.activity.ktx)
    implementation(libs.appcompat)
    implementation(libs.constraintlayout)
    implementation(libs.material)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.firestore)
    implementation(libs.firebase.auth)
    implementation(libs.work.runtime)
    testImplementation(libs.junit)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.ext.junit)
}