import java.util.Properties

/**
 * Root settings for the FlixelGDX 3D build.
 *
 * <p>Declares the build-logic included build so convention plugins are available to the module,
 * and centralizes repository declarations, including where the published FlixelGDX framework
 * artifacts (`org.flixelgdx:flixelgdx-core` and `org.flixelgdx:flixelgdx-gpu`) are resolved from.
 */

pluginManagement {
  includeBuild("build-logic")
  repositories {
    gradlePluginPortal()
    mavenCentral()
    maven("https://s01.oss.sonatype.org")
    maven("https://oss.sonatype.org/content/repositories/snapshots/")
    maven("https://s01.oss.sonatype.org/content/repositories/snapshots/")
  }
}

plugins {
  id("org.gradle.toolchains.foojay-resolver-convention") version "0.9.0"
}

dependencyResolutionManagement {
  repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
  repositories {
    mavenCentral()
    gradlePluginPortal()
    maven("https://s01.oss.sonatype.org")
    maven("https://oss.sonatype.org/content/repositories/snapshots/")
    maven("https://s01.oss.sonatype.org/content/repositories/snapshots/")
    maven("https://jitpack.io")
  }
}

rootProject.name = "flixelgdx-3d"

include("flixelgdx-3d")

// The framework checkout to build against, as a composite build. The first value found wins: the
// flixelgdx.dir Gradle property (-Pflixelgdx.dir=...), flixelgdx.dir in local.properties, the
// FLIXELGDX_DIR environment variable, and finally a sibling ../flixelgdx checkout when one exists. A
// relative path is resolved against this directory. Without any of them, the framework is resolved
// from the repositories above.
val flixelgdxDir = run {
  val fromGradle = providers.gradleProperty("flixelgdx.dir").orNull
  val fromLocal = File(settingsDir, "local.properties").takeIf { it.isFile }?.let { f ->
    Properties().also { p -> f.inputStream().use(p::load) }.getProperty("flixelgdx.dir")
  }
  val fromEnv = providers.environmentVariable("FLIXELGDX_DIR").orNull
  listOf(fromGradle, fromLocal, fromEnv).firstOrNull { !it.isNullOrBlank() }
    ?.let { raw -> File(raw.trim()).let { if (it.isAbsolute) it else File(settingsDir, raw.trim()).canonicalFile } }
}
if (flixelgdxDir != null) {
  if (!File(flixelgdxDir, "settings.gradle.kts").isFile) {
    throw GradleException("flixelgdx.dir points at ${flixelgdxDir.absolutePath}, which is not a FlixelGDX checkout.")
  }
  includeBuild(flixelgdxDir)
} else if (file("../flixelgdx").isDirectory) {
  includeBuild("../flixelgdx")
}
