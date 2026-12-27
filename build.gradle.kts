import org.gradle.testing.jacoco.plugins.JacocoPluginExtension
import org.gradle.testing.jacoco.tasks.JacocoReport
import org.jetbrains.kotlin.gradle.tasks.KotlinJvmCompile

plugins {
    // this is necessary to avoid the plugins to be loaded multiple times
    // in each subproject's classloader
    alias(libs.plugins.androidApplication) apply false
    alias(libs.plugins.androidMultiplatformLibrary) apply false
    alias(libs.plugins.composeMultiplatform) apply false
    alias(libs.plugins.composeCompiler) apply false
    alias(libs.plugins.kotlinJvm) apply false
    alias(libs.plugins.kotlinMultiplatform) apply false
}

if (providers.gradleProperty("setwise.androidDeviceCoverage").map(String::toBoolean).getOrElse(false)) {
    pluginManager.apply("jacoco")
    extensions.configure<JacocoPluginExtension> { toolVersion = libs.versions.jacoco.get() }

    val shared = project(":shared")
    val app = project(":androidApp")
    // JacocoReport skips an empty input and accepts a single suite. Require both first.
    val deviceData = tasks.register("checkAndroidDeviceCoverageData") {
        for ((module, suite) in listOf(shared to "connectedAndroidDeviceTest", app to "connectedDebugAndroidTest")) {
            val data = files(module.tasks.named(suite)).asFileTree.matching { include("**/*.ec") }
            inputs.files(data)
            doLast {
                check(!data.isEmpty && data.all { it.length() > 0 }) { "Missing or empty coverage data for $suite" }
            }
        }
    }

    tasks.register<JacocoReport>("androidDeviceCoverageReport") {
        group = "verification"
        description = "Measure shared and application code across both Android device suites."
        // The individual AGP reports miss shared code exercised from the app's Activity.
        executionData(deviceData.map { it.inputs.files })
        classDirectories.from(
            shared.tasks.named<KotlinJvmCompile>("compileAndroidMain").flatMap { it.destinationDirectory },
            app.tasks.named<KotlinJvmCompile>("compileDebugKotlin").flatMap { it.destinationDirectory },
        )
        sourceDirectories.from(shared.files("src/commonMain/kotlin", "src/androidMain/kotlin"), app.file("src/main/kotlin"))
        reports {
            xml.required.set(true)
            html.required.set(true)
            xml.outputLocation.set(layout.buildDirectory.file("reports/android-device/report.xml"))
            html.outputLocation.set(layout.buildDirectory.dir("reports/android-device/html"))
        }
    }
}
