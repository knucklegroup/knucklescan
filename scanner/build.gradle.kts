plugins {
    alias(libs.plugins.jetbrainsKotlinJvm)
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21)
    }
}

dependencies {
    implementation(libs.opencv.java)

    testImplementation(libs.junit)
    testImplementation(libs.assertj)
}

tasks.withType<Test> {
    // OpenCV natives (org.openpnp) extract per-process; keep forked JVMs quiet.
    systemProperty("java.awt.headless", "true")
}
