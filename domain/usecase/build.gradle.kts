plugins {
    id("velo.jvm.library")
}

dependencies {
    api(projects.core.model)
    api(projects.domain.repository)
    implementation(projects.core.common)
    implementation(projects.domain.calculation)
    api(projects.domain.analytics)
    implementation(projects.core.export)
    implementation(libs.javax.inject)
}

dependencies {
    testImplementation(testFixtures(projects.domain.repository))
}

dependencies {
    testImplementation(testFixtures(projects.core.export))
}
