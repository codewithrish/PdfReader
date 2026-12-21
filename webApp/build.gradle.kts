plugins {
    alias(libs.plugins.kotlin.multiplatform)
}

kotlin {
    js {
        browser {
            commonWebpackConfig { outputFileName = "one-app.js" }
        }
        binaries.executable()
    }

    sourceSets {
        jsMain {
            resources.srcDir("${rootDir}/app/src/main/res/font")
            dependencies {
                implementation(project(":shared"))
                implementation(libs.kotlinx.serialization.json)
                implementation(npm("@cantoo/pdf-lib", "2.11.1"))
                implementation(npm("pdfjs-dist", "5.4.624"))
                implementation(npm("fflate", "0.8.2"))
                implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
            }
        }
    }
}
