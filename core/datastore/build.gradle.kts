plugins {
    id("velo.android.library")
    id("velo.hilt")
}

android {
    namespace = "com.velo.core.datastore"
}

dependencies {
    implementation(projects.core.common)
    implementation(projects.domain.repository)
    implementation(libs.androidx.datastore.preferences)
}
