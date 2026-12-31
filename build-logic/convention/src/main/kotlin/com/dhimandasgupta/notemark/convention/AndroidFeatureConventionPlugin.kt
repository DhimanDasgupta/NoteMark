package com.dhimandasgupta.notemark.convention

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies

/**
 * A `feat-*` module: Android library + Compose + kotlinx.serialization + Metro, with the modules
 * and libraries every feature screen is built on. Anything only some features need (for example
 * `:common-core`, the app-state modules, paging, protobuf) stays in the feature's own build file.
 */
class AndroidFeatureConventionPlugin : Plugin<Project> {
  override fun apply(target: Project) =
    with(target) {
      pluginManager.apply("notemark.android.library")
      pluginManager.apply("notemark.android.compose")
      optInToComposeStyles()
      pluginManager.apply("org.jetbrains.kotlin.plugin.serialization")
      pluginManager.apply("dev.zacsweers.metro")

      dependencies {
        commonModules.forEach { add("implementation", project(it)) }
        commonLibraries.forEach { add("implementation", libs.findLibrary(it).get()) }
        add("debugImplementation", libs.findLibrary("androidx-ui-tooling").get())
        commonTestLibraries.forEach { add("testImplementation", libs.findLibrary(it).get()) }
      }
    }

  private companion object {
    val commonModules =
      listOf(":common-android", ":common-compose", ":common-data", ":common-navigation-api")

    val commonLibraries =
      listOf(
        "androidx-material3",
        "androidx-ui",
        "androidx-ui-tooling-preview",
        "androidx-activity-compose",
        "androidx-navigation3-runtime",
        "kotlinx-coroutines-core",
        "kotlinx-serialization-core",
        "flow-redux",
        "molecule",
      )

    val commonTestLibraries = listOf("kotlinx-coroutines-test", "turbine")
  }
}
