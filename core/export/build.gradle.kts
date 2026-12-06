plugins {
    id("velo.jvm.library")
    `java-test-fixtures`
}

dependencies {
    api(projects.core.model)
}
