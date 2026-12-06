// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
  alias(libs.plugins.android.application) apply false
  alias(libs.plugins.kotlin.compose) apply false
  alias(libs.plugins.google.devtools.ksp) apply false
  alias(libs.plugins.secrets) apply false
  alias(libs.plugins.google.services) apply false
}

tasks.register("bumpPatchVersion") {
  group = "versioning"
  description = "Increments VERSION_PATCH by 1 (+0.0.1) and VERSION_CODE by 1 in version.properties"
  doLast {
    val file = rootProject.file("version.properties")
    val props = java.util.Properties()
    file.inputStream().use { props.load(it) }
    val major = props.getProperty("VERSION_MAJOR", "1").toInt()
    val minor = props.getProperty("VERSION_MINOR", "0").toInt()
    val patch = props.getProperty("VERSION_PATCH", "0").toInt() + 1
    val code = props.getProperty("VERSION_CODE", "1").toInt() + 1
    file.writeText(
      "VERSION_MAJOR=$major\nVERSION_MINOR=$minor\nVERSION_PATCH=$patch\nVERSION_CODE=$code\n"
    )
    println("Bumped version to $major.$minor.$patch (versionCode=$code)")
  }
}
