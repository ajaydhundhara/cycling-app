package com.velo.buildlogic

import org.gradle.api.JavaVersion
import org.gradle.api.Project
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.withType
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

internal val VELO_JAVA_VERSION = JavaVersion.VERSION_17

/** Shared Kotlin compiler settings for both Android and pure-JVM modules. */
internal fun Project.configureKotlinCompiler() {
    tasks.withType<KotlinCompile>().configureEach {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
            allWarningsAsErrors.set(providers.gradleProperty("velo.warningsAsErrors").map(String::toBoolean).orElse(false))
            freeCompilerArgs.addAll(
                "-opt-in=kotlin.RequiresOptIn",
                "-Xconsistent-data-class-copy-visibility",
            )
        }
    }
}

internal fun Project.configureJvmJava() {
    extensions.configure<JavaPluginExtension> {
        sourceCompatibility = VELO_JAVA_VERSION
        targetCompatibility = VELO_JAVA_VERSION
    }
}
