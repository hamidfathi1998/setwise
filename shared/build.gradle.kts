import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

val coverageProof = providers.gradleProperty("setwise.coverageProof").map(String::toBoolean).getOrElse(false)
val deviceCoverage = providers.gradleProperty("setwise.androidDeviceCoverage").map(String::toBoolean).getOrElse(false)
val coveragePhase = providers.gradleProperty("setwise.coveragePhase").orElse("positive")
val clientContractCoverage = providers.gradleProperty("setwise.clientContractCoverage").map(String::toBoolean).getOrElse(false)
require(!(coverageProof && (clientContractCoverage || deviceCoverage))) { "Run coverage fixtures separately from product coverage" }

kotlin {
    listOf(
        iosArm64(),
        iosSimulatorArm64()
    ).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "Shared"
            isStatic = true
        }
    }
    jvm()
    js {
        browser()
        binaries.executable()
    }
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        browser()
        binaries.executable()
    }
    android {
        namespace = "ir.hfathi.setwise.shared"
        compileSdk {
            version = release(libs.versions.android.compileSdk.get().toInt()) {
                minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt()
            }
        }
        minSdk = libs.versions.android.minSdk.get().toInt()
        if (coverageProof) testNamespace = "ir.hfathi.setwise.coverageproof"
        if (coverageProof || deviceCoverage) testCoverage.jacocoVersion = libs.versions.jacoco.get()
        compilerOptions {
            jvmTarget = JvmTarget.JVM_11
        }
        androidResources {
            enable = true
        }
        withHostTest {
            isIncludeAndroidResources = true
        }
        withDeviceTestBuilder {
            sourceSetTreeName = "test"
        }.configure {
            instrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
            instrumentationRunnerArguments["sw014BaseUrl"] = providers.environmentVariable("SETWISE_HTTP_PROBE_BASE").orElse("").get()
            if (coverageProof || deviceCoverage) enableCoverage = true
            if (coverageProof) {
                instrumentationRunnerArguments["class"] = if (coveragePhase.get() == "negative")
                    "ir.hfathi.setwise.coverageproof.CoverageFixtureTest#coversMostOutcomes"
                else "ir.hfathi.setwise.coverageproof.CoverageFixtureTest,ir.hfathi.setwise.coverageproof.RenderFixtureTest"
            }
        }
    }
    applyDefaultHierarchyTemplate()
    sourceSets {
        // One native-font decoder for all Skia-backed clients; keep the default target hierarchy.
        listOf("jvmMain", "iosMain", "webMain").forEach {
            getByName(it).kotlin.srcDir("src/skiaMain/kotlin")
        }
        if (coverageProof) {
            commonMain { kotlin.srcDir(rootProject.file(".github/probes/coverage/fixtures/commonMain")) }
            commonTest { kotlin.srcDir(rootProject.file(".github/probes/coverage/fixtures/commonTest")) }
        }
        androidMain.dependencies {
            implementation(libs.compose.uiToolingPreview)
            implementation(libs.compose.uiTooling)
            implementation(libs.ktor.client.android)
        }
        commonMain.dependencies {
            implementation(libs.ktor.client.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.kotlinx.coroutinesCore)
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(libs.compose.ui)
            implementation(libs.compose.components.resources)
            implementation(libs.compose.uiToolingPreview)
            implementation(libs.androidx.lifecycle.viewmodelCompose)
            implementation(libs.androidx.lifecycle.runtimeCompose)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.ktor.client.mock)
            implementation(libs.kotlinx.coroutinesTest)
        }
        jvmTest.dependencies {
            implementation(libs.sqlite.jdbc)
            implementation(libs.compose.uiTestJunit4)
        }
        jvmMain.dependencies {
            implementation(libs.ktor.client.cio)
        }
        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
        }
        webMain.dependencies {
            implementation(libs.ktor.client.js)
        }
        jsMain.dependencies {
            implementation(libs.wrappers.browser)
        }
        getByName("androidDeviceTest").dependencies {
            implementation(libs.androidx.testRunner)
            implementation(libs.junit)
        }
    }
}

dependencies {
    androidRuntimeClasspath(libs.compose.uiTooling)
    if (coverageProof || deviceCoverage) {
        // The KMP test target APK also contains instrumented AndroidX startup classes.
        // Its offline runtime must be available before the test APK's classloader starts.
        androidRuntimeClasspath("org.jacoco:org.jacoco.agent:${libs.versions.jacoco.get()}:runtime")
    }
}

tasks.named<Test>("jvmTest") {
    // Separate real JVM processes must receive the test fixture's actual runtime classpath.
    doFirst { systemProperty("setwise.storageProbe.classpath", classpath.asPath) }
}

if (coverageProof) {
    extra["setwiseJacocoVersion"] = libs.versions.jacoco.get()
    apply(from = rootProject.file(".github/probes/coverage/coverage.gradle"))
}

if (clientContractCoverage) {
    extra["setwiseJacocoVersion"] = libs.versions.jacoco.get()
    apply(from = rootProject.file(".github/probes/coverage/client-contracts.gradle"))
}
