plugins {
    alias(libs.plugins.kotlinJvm)
    `java-library`
}

kotlin {
    jvmToolchain(21)
}
