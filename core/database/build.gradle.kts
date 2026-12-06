plugins {
    id("velo.android.library")
    id("velo.hilt")
    alias(libs.plugins.room)
}

android {
    namespace = "com.velo.core.database"
    testOptions.unitTests.isIncludeAndroidResources = true
    // Exported schemas are test assets so MigrationTestHelper can validate them.
    sourceSets.getByName("test").assets.srcDir("$projectDir/schemas")
}

room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    implementation(projects.core.common)
    implementation(projects.domain.repository)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.androidx.room.testing)
}
