plugins {
  id("flixelgdx.java-library")
  jacoco
}

dependencies {
  api(libs.flixelgdx.core)
  implementation(libs.flixelgdx.gpu)
  implementation(libs.jetbrains.annotations)

  testRuntimeOnly(libs.junit.platform.launcher)
  testImplementation(platform(libs.junit.bom))
  testImplementation(libs.junit.jupiter)

  // The GPU tests render on Dawn's null backend, a fake GPU that validates every command but draws nothing, so
  // they need no graphics card or display. The natives of the machine running the tests are picked at run time.
  testImplementation(libs.jwebgpu.ffm)
  testRuntimeOnly(libs.jwebgpu.natives.linux.x64)
  testRuntimeOnly(libs.jwebgpu.natives.linux.aarch64)
  testRuntimeOnly(libs.jwebgpu.natives.windows.x64)
  testRuntimeOnly(libs.jwebgpu.natives.windows.aarch64)
  testRuntimeOnly(libs.jwebgpu.natives.macos.x64)
  testRuntimeOnly(libs.jwebgpu.natives.macos.aarch64)
}

jacoco {
  toolVersion = libs.versions.jacoco.get()
}

val narrowedTestRun = gradle.startParameter.taskRequests.any { "--tests" in it.args }

val mainCode = fileTree("src/main/java") {
  include("**/*.java")
  exclude("**/package-info.java")
}
val testCode = fileTree("src/test/java") {
  include("**/*.java")
}

// JaCoCo skips the coverage check when no test ran, which would let real code pass with no tests at
// all. This task closes that gap: it only lets an empty test set through while the module has no
// code besides package-info.java files.
val requireTests = tasks.register("requireTests") {
  group = "verification"
  description = "Fails when the module has code but no unit tests."
  val hasMainCode = provider { !mainCode.isEmpty }
  val hasTestCode = provider { !testCode.isEmpty }
  doLast {
    if (hasMainCode.get() && !hasTestCode.get()) {
      throw GradleException("flixelgdx-3d has code but no unit tests under src/test/java.")
    }
  }
}

val coverageVerification = tasks.named<JacocoCoverageVerification>("jacocoTestCoverageVerification") {
  description = "Fails when the unit tests cover less than 70% of lines or 60% of branches."
  onlyIf("the whole test suite ran") { !narrowedTestRun }
  violationRules {
    rule {
      limit {
        counter = "LINE"
        minimum = "0.70".toBigDecimal()
      }
      limit {
        counter = "BRANCH"
        minimum = "0.60".toBigDecimal()
      }
    }
  }
}

// The javadoc tool fails when a module has no class to document, so it waits until the first
// class besides package-info.java exists. From then on it runs, with doclint, like in any module.
tasks.named<Javadoc>("javadoc") {
  val hasMainCode = provider { !mainCode.isEmpty }
  onlyIf("the module has code to document") { hasMainCode.get() }
}

tasks.named<Test>("test") {
  useJUnitPlatform()

  // jwebgpu-ffm calls Dawn through Java's foreign function API.
  jvmArgs("--enable-native-access=ALL-UNNAMED")

  finalizedBy(requireTests, tasks.named("jacocoTestReport"), coverageVerification)
}

tasks.named("check") {
  dependsOn(requireTests, coverageVerification)
}
