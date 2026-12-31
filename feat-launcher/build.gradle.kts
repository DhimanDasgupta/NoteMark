plugins {
  alias(libs.plugins.notemark.android.feature)
}

android {
  namespace = "com.dhimandasgupta.notemark.features.launcher"
}

dependencies {
  // The shared feature stack (common modules, Compose, nav3, FlowRedux, Molecule) comes from
  // the feature convention plugin; only this module's extras are listed here.
  implementation(project(":common-state-event-api"))
  implementation(project(":common-state-event-impl"))

  implementation(libs.androidx.ui.graphics)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.kotlinx.collections.immutable)
  implementation(libs.kotlin.protobuf)

  // junit, kotlin("test"), coroutines-test and turbine come from the feature convention plugin.
  testImplementation(platform(libs.ktor.bom))
  testImplementation(libs.ktor.client.auth)
  testImplementation(libs.mockito.core)
  testImplementation(libs.mockito.kotlin)
}
