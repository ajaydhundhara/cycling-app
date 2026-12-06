import com.android.build.api.dsl.LibraryExtension
import com.velo.buildlogic.VELO_JAVA_VERSION
import com.velo.buildlogic.configureKotlinCompiler
import com.velo.buildlogic.lib
import com.velo.buildlogic.libs
import com.velo.buildlogic.versionInt
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies

/** Plain Android library conventions (no Compose). */
class AndroidLibraryConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("com.android.library")

        extensions.configure<LibraryExtension> {
            compileSdk {
                version = release(libs.versionInt("compileSdk")) {
                    minorApiLevel = libs.versionInt("compileSdkMinor")
                }
            }
            defaultConfig {
                minSdk = libs.versionInt("minSdk")
                testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
                consumerProguardFiles("consumer-rules.pro")
            }
            compileOptions {
                sourceCompatibility = VELO_JAVA_VERSION
                targetCompatibility = VELO_JAVA_VERSION
            }
            testOptions {
                unitTests.isReturnDefaultValues = true
            }
        }
        configureKotlinCompiler()

        dependencies {
            add("testImplementation", libs.lib("junit4"))
            add("testImplementation", libs.lib("kotlinx-coroutines-test"))
            add("testImplementation", libs.lib("turbine"))
            add("testImplementation", libs.lib("mockk"))
        }
    }
}
