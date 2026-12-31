package com.dhimandasgupta.notemark.convention

import com.android.build.api.dsl.ApplicationExtension
import com.android.build.api.dsl.LibraryExtension
import com.skydoves.compose.stability.gradle.StabilityAnalyzerExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies
import org.jetbrains.kotlin.compose.compiler.gradle.ComposeCompilerGradlePluginExtension
import org.jetbrains.kotlin.gradle.dsl.KotlinAndroidProjectExtension

/**
 * Compose compiler plus the stability analyzer, both reading the shared root
 * `compose-stability.conf`. Apply alongside an Android application or library plugin.
 *
 * The app also gets the opt-in for the experimental Compose Styles API. Libraries opt in themselves
 * (see [optInToComposeStyles]), because the marker is unresolved in modules without Compose
 * Foundation.
 */
class AndroidComposeConventionPlugin : Plugin<Project> {
  override fun apply(target: Project) =
    with(target) {
      pluginManager.apply("org.jetbrains.kotlin.plugin.compose")
      pluginManager.apply("com.github.skydoves.compose.stability.analyzer")

      pluginManager.withPlugin("com.android.application") {
        extensions.configure<ApplicationExtension> { buildFeatures.compose = true }
        optInToComposeStyles()
      }
      pluginManager.withPlugin("com.android.library") {
        extensions.configure<LibraryExtension> { buildFeatures.compose = true }
      }

      val stabilityConfig = layout.settingsDirectory.file("compose-stability.conf")

      extensions.configure<ComposeCompilerGradlePluginExtension> {
        stabilityConfigurationFiles.add(stabilityConfig)
      }

      extensions.configure<StabilityAnalyzerExtension> {
        stabilityConfigurationFiles.add(stabilityConfig)
      }

      // Aligns every Compose artifact the module declares, including debug-only tooling.
      dependencies {
        add("implementation", platform(libs.findLibrary("androidx-compose-bom").get()))
      }
    }
}

/**
 * Opts the module in to the experimental Compose Styles API. AGP's built-in Kotlin registers the
 * extension alongside the Android plugin, so call this after that plugin is applied.
 */
internal fun Project.optInToComposeStyles() {
  extensions.configure<KotlinAndroidProjectExtension> {
    compilerOptions.optIn.add("androidx.compose.foundation.style.ExperimentalFoundationStyleApi")
  }
}
