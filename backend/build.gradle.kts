plugins {
    alias(libs.plugins.kotlinJvm)
    application
    jacoco
}

kotlin {
    jvmToolchain(21)
}

application {
    mainClass.set("ir.hfathi.setwise.backend.BackendEntrypoint")
}

dependencies {
    implementation(project(":backend:domain"))
    implementation(project(":backend:contract"))
    implementation(libs.ktor.server.core)
    implementation(libs.ktor.server.cio)

    testImplementation(libs.kotlin.test)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutinesCore)
    testImplementation(libs.kotlinx.coroutinesTest)
}

jacoco {
    toolVersion = libs.versions.jacoco.get()
}

val backendChildCoverage = layout.buildDirectory.file("jacoco/backend-child.exec")
val cleanBackendChildCoverage = tasks.register<Delete>("cleanBackendChildCoverage") {
    delete(backendChildCoverage)
}

tasks.named<Test>("test") {
    dependsOn(cleanBackendChildCoverage)
    outputs.file(backendChildCoverage)
    // Forked entrypoint tests need the actual test runtime classpath and isolated coverage output.
    systemProperty("setwise.backend.testClasspath", classpath.asPath)
    systemProperty("setwise.backend.childJacocoOutput", backendChildCoverage.get().asFile.absolutePath)
}

tasks.jacocoTestReport {
    dependsOn(tasks.test)
    executionData(backendChildCoverage)
    reports {
        xml.required.set(true)
        html.required.set(true)
    }
}
