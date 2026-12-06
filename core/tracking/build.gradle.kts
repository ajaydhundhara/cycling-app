plugins {
    id("velo.jvm.library")
}

// Pure Kotlin: the tracking engine has no Android dependency, so the whole ride lifecycle
// is unit-testable on the JVM. The Android foreground service (Milestone 4) hosts it.
dependencies {
    api(projects.core.model)
    api(projects.domain.repository)
    implementation(projects.domain.calculation)
    implementation(projects.core.common)
    implementation(libs.javax.inject)
    implementation(libs.kotlinx.coroutines.core)

    testImplementation(testFixtures(projects.domain.repository))
}
