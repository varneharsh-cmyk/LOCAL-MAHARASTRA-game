// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
  alias(libs.plugins.android.application) apply false
  alias(libs.plugins.kotlin.compose) apply false
  alias(libs.plugins.google.devtools.ksp) apply false
  alias(libs.plugins.secrets) apply false
  alias(libs.plugins.google.services) apply false
}

tasks.register<Copy>("exportProjectApk") {
  dependsOn(":app:assembleDebug")
  from(layout.projectDirectory.file("app/build/outputs/apk/debug/app-debug.apk"))
  into(layout.projectDirectory.dir("apk"))
  rename { "Local_Maharashtra.apk" }
}

tasks.register<Copy>("exportWebApk") {
  dependsOn(":app:assembleDebug")
  from(layout.projectDirectory.file("app/build/outputs/apk/debug/app-debug.apk"))
  into(layout.projectDirectory.dir("web_export"))
  rename { "Local_Maharashtra.apk" }
}

tasks.register<Copy>("exportAdminApk") {
  dependsOn(":adminapp:assembleDebug")
  from(layout.projectDirectory.file("adminapp/build/outputs/apk/debug/adminapp-debug.apk"))
  into(layout.projectDirectory.dir("apk"))
  rename { "Local_Maharashtra_Admin.apk" }
}

tasks.register("exportAllApks") {
  dependsOn("exportProjectApk", "exportWebApk", "exportAdminApk")
}

