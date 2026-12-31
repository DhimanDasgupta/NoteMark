plugins {
  alias(libs.plugins.notemark.android.feature)
}

android {
  namespace = "com.dhimandasgupta.notemark.features.settings"
}

dependencies {
  // The shared feature stack (common modules, Compose, nav3, FlowRedux, Molecule) comes from
  // the feature convention plugin; only this module's extras are listed here.
  implementation(project(":common-core"))
  implementation(project(":common-state-event-api"))
  implementation(project(":common-state-event-impl"))

  implementation(libs.androidx.ui.graphics)
  implementation(libs.androidx.material.icons.extended)
  implementation(libs.androidx.material3.adaptive.navigation3)
  implementation(libs.kotlinx.collections.immutable)
  implementation(libs.kotlin.protobuf)

  // junit, kotlin("test"), coroutines-test and turbine come from the feature convention plugin.
  testImplementation(platform(libs.ktor.bom))
  testImplementation(libs.ktor.client.auth)
  testImplementation(libs.mockito.core)
  testImplementation(libs.mockito.kotlin)
}
