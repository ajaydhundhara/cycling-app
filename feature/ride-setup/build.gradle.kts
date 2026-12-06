plugins {
    id("velo.android.feature")
}

android {
    namespace = "com.velo.feature.ridesetup"
}

dependencies {
    implementation(projects.core.permissions)
}
