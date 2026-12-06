plugins {
    id("velo.jvm.library")
}

dependencies {
    api(projects.core.model)
    api(projects.domain.repository)
    implementation(projects.core.common)
    implementation(libs.javax.inject)
}

dependencies {
    testImplementation(testFixtures(projects.domain.repository))
}
