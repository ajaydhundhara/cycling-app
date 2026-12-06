import com.android.build.api.dsl.ApplicationExtension
import com.velo.buildlogic.VELO_JAVA_VERSION
import com.velo.buildlogic.configureKotlinCompiler
import com.velo.buildlogic.lib
import com.velo.buildlogic.libs
import com.velo.buildlogic.pluginId
import com.velo.buildlogic.versionInt
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies

/**
 * Application module conventions. AGP 9 compiles Kotlin itself ("built-in Kotlin"),
 * so the separate `org.jetbrains.kotlin.android` plugin is intentionally not applied.
 */
class AndroidApplicationConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("com.android.application")
        pluginManager.apply(libs.pluginId("kotlin-compose"))

        extensions.configure<ApplicationExtension> {
            compileSdk {
                version = release(libs.versionInt("compileSdk")) {
                    minorApiLevel = libs.versionInt("compileSdkMinor")
                }
            }
            defaultConfig {
                minSdk = libs.versionInt("minSdk")
                targetSdk = libs.versionInt("targetSdk")
                testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
                vectorDrawables.useSupportLibrary = true
            }
            compileOptions {
                sourceCompatibility = VELO_JAVA_VERSION
                targetCompatibility = VELO_JAVA_VERSION
            }
            buildFeatures {
                compose = true
                buildConfig = true
            }
            testOptions {
                unitTests.isReturnDefaultValues = true
            }
            packaging {
                resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "/META-INF/LICENSE*")
            }
        }
        configureKotlinCompiler()

        dependencies {
            val bom = libs.lib("androidx-compose-bom")
            add("implementation", platform(bom))
            add("androidTestImplementation", platform(bom))
            add("debugImplementation", libs.lib("androidx-compose-ui-tooling"))
        }
    }
}
