import java.util.Properties

plugins {
    id("velo.android.application")
    id("velo.hilt")
    alias(libs.plugins.kotlin.serialization)
}

/**
 * Release signing (docs/RELEASE.md). The key never enters the repository: it is described by
 * `keystore.properties` in the project root (git-ignored), or by the file named with
 * `-Pvelo.signing.properties=/path/to/file`. Without that file the release build is unsigned.
 * An incomplete file fails the build instead of silently producing an unsigned release.
 */
val releaseSigning: Properties? = run {
    val path = providers.gradleProperty("velo.signing.properties").orNull
    val file = if (path != null) file(path) else rootProject.file("keystore.properties")
    if (path != null && !file.isFile) throw GradleException("Signing properties not found: $file")
    val text = providers.fileContents(rootProject.layout.projectDirectory.file(file.absolutePath)).asText.orNull
        ?: return@run null
    Properties().apply { load(text.reader()) }.also { props ->
        val missing = listOf("storeFile", "storePassword", "keyAlias", "keyPassword").filter { props.getProperty(it).isNullOrBlank() }
        if (missing.isNotEmpty()) throw GradleException("$file is missing: ${missing.joinToString()}")
        // A relative storeFile is resolved against the properties file's folder.
        val store = File(props.getProperty("storeFile")).let { if (it.isAbsolute) it else File(file.parentFile, it.path) }
        if (!store.isFile) throw GradleException("Keystore not found: $store (from $file)")
        props.setProperty("storeFile", store.absolutePath)
    }
}

android {
    namespace = "com.velo.app"

    defaultConfig {
        applicationId = "com.velo.cycling"
        versionCode = 1
        versionName = "0.1.0"
    }

    signingConfigs {
        releaseSigning?.let { props ->
            create("release") {
                storeFile = file(props.getProperty("storeFile"))
                storePassword = props.getProperty("storePassword")
                keyAlias = props.getProperty("keyAlias")
                keyPassword = props.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }

    testOptions.unitTests.isIncludeAndroidResources = true
}

dependencies {
    implementation(projects.core.model)
    implementation(projects.core.common)
    implementation(projects.core.designSystem)
    implementation(projects.core.datastore)
    implementation(projects.core.database)
    implementation(projects.core.location)
    implementation(projects.core.tracking)
    implementation(projects.core.bluetooth)
    implementation(projects.core.platform)
    implementation(projects.service.rideTracking)
    implementation(projects.domain.repository)
    implementation(projects.domain.usecase)

    implementation(projects.feature.home)
    implementation(projects.feature.rideSetup)
    implementation(projects.feature.liveRide)
    implementation(projects.feature.rideHistory)
    implementation(projects.feature.rideDetails)
    implementation(projects.feature.progress)
    implementation(projects.feature.settings)
    implementation(projects.feature.sensorManagement)
    implementation(projects.feature.export)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit4)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.hilt.android.testing)
    testImplementation(testFixtures(projects.core.common))
    testImplementation(testFixtures(projects.domain.repository))
    kspTest(libs.hilt.compiler)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.hilt.android.testing)
    kspAndroidTest(libs.hilt.compiler)
}
