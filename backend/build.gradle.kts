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

val integrationTestSourceSet = sourceSets.create("integrationTest") {
    compileClasspath += sourceSets.main.get().output
    runtimeClasspath += sourceSets.main.get().output
}
configurations[integrationTestSourceSet.implementationConfigurationName].extendsFrom(configurations.testImplementation.get())
configurations[integrationTestSourceSet.runtimeOnlyConfigurationName].extendsFrom(configurations.testRuntimeOnly.get())

dependencies {
    implementation(project(":backend:domain"))
    implementation(project(":backend:contract"))
    implementation(libs.ktor.server.core)
    implementation(libs.ktor.server.cio)
    implementation(libs.ktor.server.content.negotiation)
    implementation(libs.ktor.serialization.json)
    implementation(libs.slf4j.api)
    runtimeOnly(libs.logback.classic)

    testImplementation(libs.logback.classic)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutinesCore)
    testImplementation(libs.kotlinx.coroutinesTest)

    add(integrationTestSourceSet.implementationConfigurationName, libs.testcontainers.postgresql)
    add(integrationTestSourceSet.implementationConfigurationName, libs.postgresql)
    add(integrationTestSourceSet.implementationConfigurationName, libs.flyway.core)
    add(integrationTestSourceSet.implementationConfigurationName, libs.flyway.postgresql)
}

tasks.processTestResources {
    from(rootProject.file("shared/src/commonMain/composeResources/files/api-errors.json"))
    from(rootProject.file("docs/openapi/v1.json")) { into("openapi") }
}

// Reuse the actual development bootstrap/migrations, without copying local .env files.
tasks.named<ProcessResources>(integrationTestSourceSet.processResourcesTaskName) {
    from(rootProject.layout.projectDirectory.dir("infra/postgres")) {
        include("*.sh", "migrations/*.sql")
        into("postgres")
    }
}

val integrationTest = tasks.register<Test>("integrationTest") {
    description = "Run isolated PostgreSQL/Testcontainers integration fixtures (requires Docker)."
    group = "verification"
    testClassesDirs = integrationTestSourceSet.output.classesDirs
    classpath = integrationTestSourceSet.runtimeClasspath
    shouldRunAfter(tasks.test)
    // Verify canonical values against an intentionally non-English JVM environment.
    systemProperty("user.language", "fa")
    systemProperty("user.country", "IR")
    systemProperty("user.timezone", "Asia/Tehran")
}

tasks.check {
    dependsOn(integrationTest)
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
    sourceSets(project(":backend:contract").extensions.getByType<SourceSetContainer>()["main"])
    executionData(backendChildCoverage)
    reports {
        xml.required.set(true)
        html.required.set(true)
    }
}
