plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.example"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.aistudio.mishkathadith.mkhz"
        minSdk = 24
        targetSdk = 35
        versionCode = 2
        versionName = "1.1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    val releaseKeystorePath = System.getenv("MISHKAT_KEYSTORE_PATH")?.takeIf { it.isNotBlank() }
    val releaseStorePassword = System.getenv("MISHKAT_STORE_PASSWORD")?.takeIf { it.isNotBlank() }
    val releaseKeyAlias = System.getenv("MISHKAT_KEY_ALIAS")?.takeIf { it.isNotBlank() }
    val releaseKeyPassword = System.getenv("MISHKAT_KEY_PASSWORD")?.takeIf { it.isNotBlank() }
    val signingVars = listOf(releaseKeystorePath, releaseStorePassword, releaseKeyAlias, releaseKeyPassword)
    val hasAnySigningVar = signingVars.any { it != null }
    val hasAllSigningVars = signingVars.all { it != null }

    val requestedReleaseBuild = gradle.startParameter.taskNames.any { task ->
        val name = task.substringAfterLast(':').lowercase()
        name in setOf("assemblerelease", "bundlerelease", "packagerelease", "validatesigningrelease", "assemble")
    }

    if (hasAnySigningVar && !hasAllSigningVars) {
        throw GradleException(
            "Incomplete release signing environment variables. Set all four: " +
                "MISHKAT_KEYSTORE_PATH, MISHKAT_STORE_PASSWORD, MISHKAT_KEY_ALIAS, MISHKAT_KEY_PASSWORD."
        )
    }

    if (requestedReleaseBuild && !hasAllSigningVars) {
        throw GradleException(
            "Release build blocked: missing signing credentials. " +
                "Configure environment variables (from GitHub Secrets in CI): " +
                "MISHKAT_KEYSTORE_PATH, MISHKAT_STORE_PASSWORD, MISHKAT_KEY_ALIAS, MISHKAT_KEY_PASSWORD. " +
                "Refusing to produce an unsigned Release APK or fall back to debug.keystore."
        )
    }

    if (hasAllSigningVars) {
        val ksFile = file(releaseKeystorePath!!)
        if (!ksFile.isFile) {
            throw GradleException("Release keystore file not found at MISHKAT_KEYSTORE_PATH=${ksFile.absolutePath}")
        }
        signingConfigs {
            create("release") {
                storeFile = ksFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            if (hasAllSigningVars) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.maxHeapSize = "2048m"
                it.forkEvery = 5
            }
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.work.runtime.ktx)
    
    // Networking
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.gson)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
