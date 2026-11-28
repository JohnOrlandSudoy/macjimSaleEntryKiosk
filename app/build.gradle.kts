plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.macjim.saleskiosk"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.macjim.saleskiosk"
        minSdk = 29
        targetSdk = 35
        versionCode = 30000
        versionName = "3.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        javaCompileOptions {
            annotationProcessorOptions {
                arguments += mapOf("room.schemaLocation" to "$projectDir/schemas")
            }
        }
    }

    sourceSets {
        getByName("androidTest") {
            assets.srcDir("$projectDir/schemas")
        }
    }

    buildFeatures {
        buildConfig = true
    }

    flavorDimensions += "api"
    productFlavors {
        create("mock") {
            dimension = "api"
            buildConfigField("boolean", "USE_MOCK_API", "true")
            buildConfigField("boolean", "FEATURE_DSR_PHOTO", "false")
            buildConfigField("boolean", "FEATURE_HANDWRITTEN", "false")
        }
        create("live") {
            dimension = "api"
            buildConfigField("boolean", "USE_MOCK_API", "false")
            buildConfigField("boolean", "FEATURE_DSR_PHOTO", "false")
            buildConfigField("boolean", "FEATURE_HANDWRITTEN", "false")
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = true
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
}

dependencies {
    implementation(libs.appcompat)
    implementation(libs.material)
    implementation(libs.constraintlayout)
    implementation(libs.recyclerview)
    implementation(libs.fragment)
    implementation(libs.lifecycle.viewmodel)
    implementation(libs.lifecycle.livedata)
    implementation(libs.room.runtime)
    annotationProcessor(libs.room.compiler)
    implementation(libs.work.runtime)
    implementation(libs.retrofit)
    implementation(libs.converter.gson)
    implementation(libs.okhttp)
    implementation(libs.security.crypto)
    implementation(libs.navigation.fragment)
    implementation(libs.navigation.ui)
    debugImplementation(libs.logging.interceptor)

    testImplementation(libs.junit)
    testImplementation(libs.room.testing)
    testImplementation(libs.work.testing)
    testImplementation(libs.mockwebserver)
    testImplementation(libs.mockito.core)
    androidTestImplementation(libs.ext.junit)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.room.testing)
}
