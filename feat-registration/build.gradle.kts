plugins {
  alias(libs.plugins.notemark.android.feature)
}

android {
  namespace = "com.dhimandasgupta.notemark.features.registration"
}

dependencies {
  // The shared feature stack (common modules, Compose, nav3, FlowRedux, Molecule) comes from
  // the feature convention plugin; only this module's extras are listed here.
  implementation(project(":common-core"))
}
