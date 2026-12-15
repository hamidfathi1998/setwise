import groovy.json.JsonOutput
import java.security.MessageDigest
import org.gradle.testing.jacoco.plugins.JacocoTaskExtension
import org.gradle.testing.jacoco.tasks.JacocoReportBase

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

jacoco {
    toolVersion = libs.versions.jacoco.get()
}

val coverageProjects = listOf(project(":backend"), project(":backend:contract"), project(":backend:domain"))
val coverageInputs = files(
    coverageProjects.map { module -> fileTree(module.layout.projectDirectory.dir("src")) },
    coverageProjects.map { module -> module.layout.projectDirectory.file("build.gradle.kts") },
    coverageProjects.map { module ->
        fileTree(module.layout.buildDirectory.dir("classes")) { include("*/main/**/*.class") }
    },
    rootProject.files(
        "build.gradle.kts", "settings.gradle.kts", "gradle.properties",
        "gradle/libs.versions.toml", "gradle/wrapper/gradle-wrapper.properties",
        "docs/openapi/v1.json", "shared/src/commonMain/composeResources/files/api-errors.json",
    ),
    fileTree(rootProject.layout.projectDirectory.dir(".github/scripts")) {
        include("*coverage*.py", "test_summary.py")
    },
)
val backendChildCoverage = layout.buildDirectory.file("jacoco/backend-child.exec")
val coverageSnapshot = layout.buildDirectory.file("jacoco/inputs.json")
val cleanBackendCoverage = tasks.register<Delete>("cleanBackendCoverage") {
    delete(backendChildCoverage, coverageSnapshot, layout.buildDirectory.dir("reports/backend-coverage"),
        layout.buildDirectory.dir("reports/jacoco/test"))
}

tasks.named<Test>("test") {
    val root = rootProject.projectDir
    val snapshot = coverageSnapshot.get().asFile
    val measured = coverageInputs
    dependsOn(cleanBackendCoverage)
    inputs.files(measured).withPathSensitivity(PathSensitivity.RELATIVE)
    outputs.files(backendChildCoverage, coverageSnapshot)
    outputs.doNotCacheIf("Coverage needs fresh parent and child JVM sessions") { true }
    extensions.getByType<JacocoTaskExtension>().sessionId = "backend-jvm"
    // Check session times against this invocation without recording host names.
    doFirst {
        val hashes = measured.files.associate { file ->
            file.relativeTo(root).invariantSeparatorsPath to
                MessageDigest.getInstance("SHA-256").digest(file.readBytes()).toHexString()
        }.toSortedMap()
        snapshot.parentFile.mkdirs()
        snapshot.writeText(JsonOutput.toJson(mapOf("started" to System.currentTimeMillis(), "inputs" to hashes)))
    }
    // Forked entrypoint tests need the actual test runtime classpath and isolated coverage output.
    systemProperty("setwise.backend.testClasspath", classpath.asPath)
    systemProperty("setwise.backend.childJacocoOutput", backendChildCoverage.get().asFile.absolutePath)
}

// Resolve the library source sets when the reporting tasks are configured.
tasks.withType<JacocoReportBase>().configureEach {
    for (library in listOf(":backend:contract", ":backend:domain")) {
        sourceSets(project(library).extensions.getByType<SourceSetContainer>()["main"])
    }
    executionData(backendChildCoverage)
}

tasks.jacocoTestReport {
    dependsOn(tasks.test)
    reports {
        xml.required.set(true)
        html.required.set(true)
    }
}

val verifyBackendCoverage = tasks.register<Exec>("verifyBackendCoverage") {
    group = "verification"
    description = "Reconcile all backend JVM sources and classes with the measured lines and branches."
    dependsOn(tasks.jacocoTestReport)
    workingDir(rootProject.projectDir)
    commandLine("python3", "-B", ".github/scripts/backend_coverage.py")
}

tasks.jacocoTestCoverageVerification {
    dependsOn(verifyBackendCoverage)
    violationRules {
        rule {
            for (metric in listOf("LINE", "BRANCH")) {
                limit {
                    counter = metric
                    value = "MISSEDCOUNT"
                    maximum = BigDecimal.ZERO
                }
            }
        }
    }
}

tasks.check {
    dependsOn(integrationTest, tasks.jacocoTestCoverageVerification)
}
