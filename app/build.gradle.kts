import com.google.firebase.appdistribution.gradle.firebaseAppDistribution

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.protobuf)
    // Hilt + KSP must be declared in the same scope (not root) — see google/dagger#3965
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.crashlytics)
    alias(libs.plugins.googleServices)
    alias(libs.plugins.kotlin.parcelize)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.firebase.app.distribution)
}

val growthKeys = listOf(
    "META_APP_ID", "META_CLIENT_TOKEN", "CLEVERTAP_ACCOUNT_ID", "CLEVERTAP_ACCOUNT_TOKEN",
    "CLEVERTAP_REGION", "APPSFLYER_DEV_KEY",
)
fun quotedConfig(value: String): String =
    "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

android {
    namespace = "com.codewithrish.pdfreader"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.codewithrish.pdfreader"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        getByName("release") {
            growthKeys.forEach { key ->
                val value = providers.gradleProperty(key).orElse(providers.environmentVariable(key)).orElse("").get()
                buildConfigField("String", key, quotedConfig(value))
            }
            manifestPlaceholders["growthCollectionEnabled"] = true
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            firebaseAppDistribution {
                artifactType = "APK"
                releaseNotesFile = "releasenotes.txt"
                testers = "hackdeveloper1027@gmail.com, merahulroshan@gmail.com, ashish.chauhan480@gmail.com"
            }
        }
        getByName("debug") {
            manifestPlaceholders["growthCollectionEnabled"] = false
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            firebaseAppDistribution {
                artifactType = "APK"
                releaseNotesFile = "releasenotes.txt"
                testers = "hackdeveloper1027@gmail.com, merahulroshan@gmail.com, ashish.chauhan480@gmail.com"
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes.add("google/protobuf/field_mask.proto")
            merges += setOf("META-INF/LICENSE*.md", "META-INF/NOTICE.md")
            excludes += setOf(
                "META-INF/DEPENDENCIES",
                "META-INF/NOTICE",
                "META-INF/LICENSE"
            )
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

protobuf {
    protoc {
        artifact = libs.protobuf.protoc.get().toString()
    }
    generateProtoTasks {
        all().forEach { task ->
            task.builtins {
                register("java") {
                    option("lite")
                }
                register("kotlin") {
                    option("lite")
                }
            }
        }
    }
}

// KSP 2 uses KspAATask (not KotlinCompile) — wire proto outputs via dependsOn (google/ksp#1590)
androidComponents {
    onVariants(selector().all()) { variant ->
        afterEvaluate {
            val capName = variant.name.replaceFirstChar { it.uppercase() }
            tasks.named("ksp${capName}Kotlin").configure {
                dependsOn("generate${capName}Proto")
            }
        }
    }
}

dependencies {
    implementation(project(":shared"))
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.ui)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    androidTestImplementation(libs.truth)
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)

    // Unit test: MockK + Flow + coroutines + assertions
    testImplementation(libs.mockk)
    testImplementation(libs.turbine)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.truth)
    // Property-Based Testing (PBT-09)
    testImplementation(libs.kotest.property)
    // Hilt testing (unit)
    testImplementation(libs.hilt.android.testing)
    kspTest(libs.hilt.compiler)
    // Room in-memory testing
    testImplementation(libs.androidx.room.testing)

    // Android instrumented test: MockK Android variant
    androidTestImplementation(libs.mockk.android)
    androidTestImplementation(libs.mockk.agent)
    androidTestImplementation(libs.hilt.android.testing)
    kspAndroidTest(libs.hilt.compiler)

    // Proto Buff
    implementation(libs.protobuf.protoc) // Protobuf runtime
    implementation(libs.protobuf.kotlin.lite)  // Optional: Kotlin extensions for Protobuf

    // Navigation
    implementation(libs.androidx.navigation.compose)

    // Hilt dependencies
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler) // Use KSP for annotation processing
    implementation(libs.androidx.hilt.navigation.compose) // Uncomment if using Hilt Navigation Compose
    implementation(libs.androidx.compose.viewmodel) // ViewModel

    // Room Database
    implementation(libs.androidx.room.runtime)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.room.ktx)

    // Datastore
    implementation(libs.androidx.dataStore)

    // Splash Screen
    implementation(libs.androidx.core.splashscreen)

    // Pdf Viewer
//    implementation(libs.bouquet)
    implementation(libs.pdf.viewer)

    // Adaptive
    implementation(libs.androidx.compose.material3.navigationSuite)
    implementation(libs.androidx.compose.material3.adaptive)
    implementation(libs.androidx.compose.material3.adaptive.layout)
    implementation(libs.androidx.compose.material3.adaptive.navigation)

    // Material Icons
    implementation(libs.androidx.compose.material.iconsExtended)

    // Serialization
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.serialization.core)

    // Time Zone
    implementation(libs.kotlinx.datetime)

    // Tracing
    implementation(libs.androidx.compose.runtime.tracing)
    implementation(libs.androidx.tracing.ktx)

    // Permissions
    implementation(libs.accompanist.permissions)

    // Timber Logging
    implementation(libs.timber)

    // Firebase
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.analytics)
    implementation(libs.firebase.crashlytics)

    // Joda Time
    implementation(libs.joda.time)

    // MixPanel
    releaseImplementation(libs.mixpanel.android)
    releaseImplementation(libs.facebook.core)
    releaseImplementation(libs.clevertap.android)
    releaseImplementation(libs.appsflyer.android)
    releaseImplementation(libs.firebase.messaging)

    // Gson
    implementation(libs.gson)

    // Google Fonts
    implementation(libs.androidx.google.fonts)

    // Pdf Box
    implementation(libs.pdfbox.android)
    implementation(libs.mlkit.ocr)
    implementation(libs.mlkit.devanagari)
    implementation(libs.mlkit.scanner)
    implementation(libs.mlkit.code.scanner)
    implementation(libs.mlkit.translate)
    implementation(libs.jexcelapi)
    implementation(libs.poi.scratchpad)
    implementation(libs.kotlinx.coroutines.play.services)

    // Lottie
    implementation(libs.lottie.compose)

    // Coil
    implementation(libs.coil.compose)

    // Custom Chrome Tab
    implementation(libs.androidx.browser)

    // Animated Navigation
//    implementation ("androidx.compose.animation:animation:1.7.5")

}

// Using Terminal
//    ./gradlew assembleRelease
//    ./gradlew appDistributionUploadRelease

// Debug
tasks.register("assembleAndDistributeDebug") {
    group = "distribution"
    description = "Builds the release APK and uploads it to Firebase App Distribution."

    dependsOn("assembleDebug", "appDistributionUploadDebug")

    doLast {
        println("Release build assembled and uploaded to Firebase App Distribution!")
    }
}

// Release
tasks.register("assembleAndDistributeRelease") {
    group = "distribution"
    description = "Builds the release APK and uploads it to Firebase App Distribution."

    dependsOn("assembleRelease", "appDistributionUploadRelease")

    doLast {
        println("Release build assembled and uploaded to Firebase App Distribution!")
    }
}
