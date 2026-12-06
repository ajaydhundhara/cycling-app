plugins {
    id("velo.android.library")
    id("velo.hilt")
}

android {
    namespace = "com.velo.core.location"
    testOptions.unitTests.isIncludeAndroidResources = true
}

dependencies {
    implementation(projects.core.common)
    implementation(projects.domain.repository)
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.play.services.location)

    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
}
