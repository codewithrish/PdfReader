plugins {
    application
    alias(libs.plugins.kotlin.jvm)
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }

application { mainClass.set("oneapp.DesktopAppKt") }

sourceSets {
    main {
        resources {
            srcDir("${rootDir}/app/src/main/res/raw")
            srcDir("${rootDir}/app/src/main/res/font")
        }
    }
}

dependencies {
    implementation(project(":shared"))
    implementation("org.apache.pdfbox:pdfbox:3.0.6")
    implementation(libs.poi.scratchpad)
    implementation(libs.jexcelapi)
    testImplementation(kotlin("test"))
}
