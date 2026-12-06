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

if (file("../flixelgdx").isDirectory) {
  includeBuild("../flixelgdx")
}
