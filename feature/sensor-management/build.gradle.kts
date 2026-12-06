plugins {
    id("velo.android.feature")
}

android {
    namespace = "com.velo.feature.sensormanagement"
}

dependencies {
    implementation(projects.core.permissions)
}
