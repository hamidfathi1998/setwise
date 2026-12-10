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

tasks.test {
    // Forked entrypoint failure tests need the actual test runtime classpath.
    doFirst { systemProperty("setwise.backend.testClasspath", classpath.asPath) }
    doFirst {
        val childOutput = layout.buildDirectory.file("jacoco/backend-child.exec").get().asFile
        delete(childOutput)
        systemProperty("setwise.backend.childJacocoOutput", childOutput.absolutePath)
    }
}

tasks.jacocoTestReport {
    dependsOn(tasks.test)
    executionData(layout.buildDirectory.file("jacoco/backend-child.exec").get().asFile)
    reports {
        xml.required.set(true)
        html.required.set(true)
    }
}
