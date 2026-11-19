plugins {
    alias(libs.plugins.android.application)
    id("com.chaquo.python")
}
android {
    namespace = "star.code42"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "star.code42"
        minSdk = 24
        targetSdk = 37
        ndk {
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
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
chaquopy {
    sourceSets {
        getByName("main") {
            setSrcDirs(listOf("src/main/python_runtime"))
        }
    }
    defaultConfig {
        version = "3.13"
        buildPython("C:/Users/mps19/AppData/Local/Programs/Python/Python313/python.exe")
    }
}
dependencies {
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.core.ktx)
    implementation(libs.material)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
}
