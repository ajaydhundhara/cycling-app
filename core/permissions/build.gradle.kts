plugins {
    id("velo.android.library.compose")
}

android {
    namespace = "com.velo.core.permissions"
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.ui)
}
