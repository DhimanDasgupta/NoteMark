plugins {
  alias(libs.plugins.notemark.android.feature)
}

android {
  namespace = "com.dhimandasgupta.notemark.features.addnote"
}

dependencies {
  // The shared feature stack (common modules, Compose, nav3, FlowRedux, Molecule) comes from
  // the feature convention plugin; only this module's extras are listed here.
  implementation(project(":common-core"))

  implementation(libs.androidx.ui.graphics)
  implementation(libs.androidx.material3.adaptive.navigation3)

  // junit, kotlin("test"), coroutines-test and turbine come from the feature convention plugin.
  testImplementation(libs.androidx.paging.common)
}
