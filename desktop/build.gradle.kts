plugins {
    alias(libs.plugins.jetbrainsKotlinJvm)
    application
}

dependencies {
    implementation(project(":scanner"))
    implementation(libs.pdfboxJvm)
    implementation(libs.pdfboxIo)
    testImplementation(libs.junit)
    testImplementation(libs.assertj)
}

application {
    mainClass.set("com.knucklescan.desktop.MainKt")
}
