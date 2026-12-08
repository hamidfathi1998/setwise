import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

val hostOs = System.getProperty("os.name").lowercase()
val hostArch = System.getProperty("os.arch").lowercase()
val javafxPlatform = when {
    hostOs.startsWith("mac") && hostArch in listOf("aarch64", "arm64") -> "mac-aarch64"
    hostOs.startsWith("mac") && hostArch in listOf("x86_64", "amd64") -> "mac"
    hostOs.startsWith("linux") && hostArch in listOf("aarch64", "arm64") -> "linux-aarch64"
    hostOs.startsWith("linux") && hostArch in listOf("x86_64", "amd64") -> "linux"
    hostOs.startsWith("windows") && hostArch in listOf("x86_64", "amd64") -> "win"
    else -> error("No verified OpenJFX classifier for this build host: $hostOs / $hostArch")
}

dependencies {
    implementation(project(":shared"))

    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.kotlinx.coroutinesSwing)

    // Explicit host classifiers avoid shipping foreign native binaries or relying on Maven profiles.
    listOf(libs.javafx.base, libs.javafx.graphics, libs.javafx.media, libs.javafx.swing).forEach {
        implementation(variantOf(it) { classifier(javafxPlatform) }) { isTransitive = false }
    }

    testImplementation(libs.junit)

    implementation(libs.compose.uiToolingPreview)
}

compose.desktop {
    application {
        mainClass = "ir.hfathi.setwise.MainKt"

        nativeDistributions {
            modules("java.desktop", "java.instrument", "java.logging", "java.xml", "jdk.crypto.ec",
                "jdk.unsupported", "jdk.unsupported.desktop")
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "ir.hfathi.setwise"
            packageVersion = "1.0.0"
        }
    }
}
