plugins {
  eclipse
  idea
  alias(libs.plugins.spotless) apply false
  alias(libs.plugins.vanniktech) apply false
}

version = gitVersion()

eclipse.project.name = "flixelgdx-3d-parent"

fun gitVersion(): String = try {
  val proc = ProcessBuilder("git", "describe", "--tags", "--abbrev=0")
    .directory(rootDir)
    .start()
  proc.waitFor()
  proc.inputStream.bufferedReader().readText().trim().removePrefix("v").ifEmpty { "unspecified" }
} catch (_: Exception) {
  "unspecified"
}

idea {
  module {
    outputDir = file("build/classes/java/main")
    testOutputDir = file("build/classes/java/test")
  }
}

tasks.register("javadocAll") {
  group = "verification"
  description = "Runs Javadoc (with doclint) on every published Java library module."
  dependsOn(":flixelgdx-3d:javadoc")
}
