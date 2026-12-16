import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("org.jetbrains.kotlin.multiplatform")
    alias(libs.plugins.android.library)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
}

kotlin {
    androidTarget {
        compilerOptions.jvmTarget.set(JvmTarget.JVM_17)
    }

    // A second platform enables common metadata compilation on Windows without Kotlin/Native.
    if (providers.gradleProperty("freeperiod.checkCommonMetadata").orNull == "true") {
        js { nodejs() }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(project(":engine"))
            api(libs.compose.mp.runtime)
            api(libs.compose.mp.ui)
            api(libs.compose.mp.resources)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }

    if (providers.gradleProperty("freeperiod.ios").orNull == "true") {
        listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
            target.binaries.framework {
                baseName = "FreePeriodShared"
            }
            target.binaries.configureEach {
                freeCompilerArgs += "-Xoverride-konan-properties=osVersionMin.${target.konanTarget.name}=16.0"
            }
        }
    }
}

android {
    namespace = "org.freeperiod.shared"
    compileSdk = 36
    buildToolsVersion = "35.0.0"
    defaultConfig {
        minSdk = 26
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

// Strings, plurals, icons and fonts for the shared UI. :app reads them through the public Res class.
compose.resources {
    publicResClass = true
    packageOfResClass = "org.freeperiod.shared.resources"
    generateResClass = always
}
