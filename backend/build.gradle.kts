plugins {
    alias(libs.plugins.kotlinJvm)
    application
    jacoco
}

kotlin {
    jvmToolchain(21)
}

application {
    mainClass.set("io.ktor.server.cio.EngineMain")
}

dependencies {
    implementation(project(":backend:domain"))
    implementation(project(":backend:contract"))
    implementation(libs.ktor.server.core)
    implementation(libs.ktor.server.cio)

    testImplementation(libs.kotlin.test)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutinesCore)
}

jacoco {
    toolVersion = libs.versions.jacoco.get()
}

tasks.test {
    // Forked entrypoint failure tests need the actual test runtime classpath.
    doFirst { systemProperty("setwise.backend.testClasspath", classpath.asPath) }
}

tasks.jacocoTestReport {
    dependsOn(tasks.test)
    reports {
        xml.required.set(true)
        html.required.set(true)
    }
}
