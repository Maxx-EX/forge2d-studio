plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.forge2d.studio"
    compileSdk = 35
    ndkVersion = "27.0.12077973"

    defaultConfig {
        applicationId = "com.forge2d.studio"
        minSdk = 26
        targetSdk = 35
        versionCode = 30201
        versionName = "3.2.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }

        /* AI 端点：源码里不留密钥，构建期从环境变量注入 */
        fun envOr(name: String, fallback: String): String =
            System.getenv(name)?.takeIf { it.isNotBlank() } ?: fallback
        val aiBase = envOr("FORGE2D_AI_BASE", "https://discovery-api.intern-ai.org.cn/v1")
        val aiKey = envOr("FORGE2D_AI_KEY", "")
        val aiModel = envOr("FORGE2D_AI_MODEL", "deepseek-v4.1-flash-1017")
        buildConfigField("String", "AI_BASE", "\"$aiBase\"")
        buildConfigField("String", "AI_KEY", "\"$aiKey\"")
        buildConfigField("String", "AI_MODEL", "\"$aiModel\"")

        externalNativeBuild {
            cmake {
                arguments += listOf("-DANDROID_STL=none", "-DCMAKE_BUILD_TYPE=Release")
                cFlags += listOf("-O2", "-std=c11")
            }
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    signingConfigs {
        getByName("debug") {
            storeFile = file("forge2d-debug.keystore")
            storePassword = "forge2d"
            keyAlias = "forge2d"
            keyPassword = "forge2d"
        }
        create("release") {
            storeFile = file("forge2d-debug.keystore")
            storePassword = "forge2d"
            keyAlias = "forge2d"
            keyPassword = "forge2d"
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
            isDebuggable = true
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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
        prefab = false
    }

    packaging {
        resources {
            excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "META-INF/*.kotlin_module")
        }
        jniLibs {
            useLegacyPackaging = false
        }
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

dependencies {
    implementation(platform(libs.compose.bom))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime)
    implementation(libs.androidx.lifecycle.runtime.compose)

    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)

    debugImplementation(libs.compose.ui.tooling)
}