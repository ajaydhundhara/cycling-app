plugins {
    id("velo.jvm.library")
    `java-test-fixtures`
}

dependencies {
    api(projects.core.model)
    api(libs.javax.inject)
    api(libs.kotlinx.coroutines.core)

    testFixturesApi(libs.junit4)
    testFixturesApi(libs.kotlinx.coroutines.test)
}
