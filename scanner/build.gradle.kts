plugins {
    alias(libs.plugins.jetbrainsKotlinJvm)
    `maven-publish`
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

// Versioned SDK artifact: com.knucklescan:scanner. The pipeline has no
// Android APIs, so plain JVM consumers (desktop tools, servers) can use it.
group = "com.knucklescan"
version = "0.1.0"

publishing {
    publications {
        create<MavenPublication>("scanner") {
            from(components["java"])
            pom {
                name.set("knucklescan scanner")
                description.set("On-device document pipeline: segmentation masks, edge detection, filtration, OCR geometry.")
                url.set("https://github.com/itsmeadarsh2008/knucklescan")
                licenses {
                    license {
                        name.set("GNU Affero General Public License v3.0")
                        url.set("https://www.gnu.org/licenses/agpl-3.0.html")
                    }
                }
            }
        }
    }
}
