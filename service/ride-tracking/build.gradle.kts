plugins {
    id("velo.android.library")
    id("velo.hilt")
}

android {
    namespace = "com.velo.service.ridetracking"
    testOptions.unitTests.isIncludeAndroidResources = true
}

dependencies {
    implementation(projects.core.common)
    implementation(projects.core.tracking)
    implementation(projects.domain.repository)
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
}
