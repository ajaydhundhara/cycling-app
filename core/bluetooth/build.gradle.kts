plugins {
    id("velo.android.library")
    id("velo.hilt")
}

android {
    namespace = "com.velo.core.bluetooth"
    testOptions.unitTests.isIncludeAndroidResources = true
}

dependencies {
    implementation(projects.core.common)
    implementation(projects.domain.repository)
    implementation(projects.domain.calculation)
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(testFixtures(projects.domain.repository))
}
