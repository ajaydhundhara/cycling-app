plugins {
    id("velo.android.application")
    id("velo.hilt")
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.velo.app"

    defaultConfig {
        applicationId = "com.velo.cycling"
        versionCode = 1
        versionName = "0.1.0"
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Signing is configured in Milestone 8 (release). Until then release builds are unsigned.
        }
    }

    testOptions.unitTests.isIncludeAndroidResources = true
}

dependencies {
    implementation(projects.core.model)
    implementation(projects.core.common)
    implementation(projects.core.designSystem)
    implementation(projects.core.datastore)
    implementation(projects.core.database)
    implementation(projects.core.location)
    implementation(projects.core.tracking)
    implementation(projects.core.bluetooth)
    implementation(projects.core.platform)
    implementation(projects.service.rideTracking)
    implementation(projects.domain.repository)
    implementation(projects.domain.usecase)

    implementation(projects.feature.home)
    implementation(projects.feature.rideSetup)
    implementation(projects.feature.liveRide)
    implementation(projects.feature.rideHistory)
    implementation(projects.feature.rideDetails)
    implementation(projects.feature.progress)
    implementation(projects.feature.settings)
    implementation(projects.feature.sensorManagement)
    implementation(projects.feature.export)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit4)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.hilt.android.testing)
    testImplementation(testFixtures(projects.core.common))
    testImplementation(testFixtures(projects.domain.repository))
    kspTest(libs.hilt.compiler)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.hilt.android.testing)
    kspAndroidTest(libs.hilt.compiler)
}
