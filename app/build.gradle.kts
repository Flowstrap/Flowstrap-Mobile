plugins {
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.flowstrap.mobile"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.flowstrap.mobile"
        minSdk = 24
        targetSdk = 36
        versionCode = providers.gradleProperty("flowstrapVersionCode").map(String::toInt).orElse(1).get()
        versionName = providers.gradleProperty("flowstrapVersionName").orElse("0.1.0").get() // x-release-please-version
        val repo = providers.gradleProperty("flowstrapRepo").orElse("Flowstrap/Flowstrap-Mobile").get()
        require(repo.matches(Regex("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+")))
        buildConfigField("String", "UPDATE_REPO", "\"$repo\"")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    val keystorePath = System.getenv("FLOWSTRAP_KEYSTORE_PATH")?.takeIf { it.isNotBlank() }
    val hasReleaseSigning = keystorePath != null &&
        !System.getenv("FLOWSTRAP_KEYSTORE_PASSWORD").isNullOrBlank() &&
        !System.getenv("FLOWSTRAP_KEY_ALIAS").isNullOrBlank() &&
        !System.getenv("FLOWSTRAP_KEY_PASSWORD").isNullOrBlank()

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(keystorePath!!)
                storePassword = System.getenv("FLOWSTRAP_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("FLOWSTRAP_KEY_ALIAS")
                keyPassword = System.getenv("FLOWSTRAP_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = if (hasReleaseSigning) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        aidl = true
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
    coreLibraryDesugaring(libs.desugar)
    implementation(libs.serialization.json)
    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)
    implementation(libs.compress)
    implementation(libs.xz)
    implementation(libs.apksig)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.kotlinx.coroutines.android)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.material3)
    implementation(libs.material.kolor)

    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
