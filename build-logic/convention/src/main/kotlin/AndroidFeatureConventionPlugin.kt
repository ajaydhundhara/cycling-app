import com.android.build.api.dsl.LibraryExtension
import com.velo.buildlogic.lib
import com.velo.buildlogic.libs
import com.velo.buildlogic.pluginId
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies

/**
 * Feature module conventions: Compose UI + Hilt ViewModels + type-safe navigation.
 * Feature modules may depend on the design system, models and use cases, never on
 * data-layer modules (database, datastore, location, bluetooth).
 */
class AndroidFeatureConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("velo.android.library.compose")
        pluginManager.apply("velo.hilt")
        pluginManager.apply(libs.pluginId("kotlin-serialization"))

        extensions.configure<LibraryExtension> {
            testOptions.unitTests.isIncludeAndroidResources = true
        }

        dependencies {
            add("implementation", project(":core:design-system"))
            add("implementation", project(":core:model"))
            add("implementation", project(":core:common"))
            add("implementation", project(":domain:usecase"))

            add("implementation", libs.lib("androidx-lifecycle-runtime-compose"))
            add("implementation", libs.lib("androidx-lifecycle-viewmodel-compose"))
            add("implementation", libs.lib("androidx-navigation-compose"))
            add("implementation", libs.lib("androidx-hilt-navigation-compose"))
            add("implementation", libs.lib("kotlinx-serialization-json"))
            add("implementation", libs.lib("androidx-compose-material3"))
            add("implementation", libs.lib("androidx-compose-material-icons-extended"))

            add("testImplementation", testFixtures(project(":core:common")))
            add("testImplementation", testFixtures(project(":domain:repository")))
            add("testImplementation", libs.lib("robolectric"))
            add("testImplementation", libs.lib("androidx-test-core"))
            add("testImplementation", libs.lib("androidx-compose-ui-test-junit4"))
            add("debugImplementation", libs.lib("androidx-compose-ui-test-manifest"))
        }
    }
}
