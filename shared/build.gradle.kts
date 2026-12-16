import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("org.jetbrains.kotlin.multiplatform")
    alias(libs.plugins.android.library)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    // FreePeriodDatabaseConstructor is an expect object, as Room KMP requires.
    compilerOptions.freeCompilerArgs.add("-Xexpect-actual-classes")

    androidTarget {
        compilerOptions.jvmTarget.set(JvmTarget.JVM_17)
    }

    // A second platform enables common metadata compilation on Windows without Kotlin/Native.
    if (providers.gradleProperty("freeperiod.checkCommonMetadata").orNull == "true") {
        js { nodejs() }
    }

    // dataMain: Room and DataStore code, shared by Android and iOS. Neither library has a JS variant, so the JS target
    // that only exists for the common metadata check stays outside it.
    applyDefaultHierarchyTemplate {
        common {
            group("data") {
                withAndroidTarget()
                group("ios")
            }
        }
    }

    sourceSets {
        // The template creates dataMain late, so it is configured once it exists.
        matching { it.name == "dataMain" }.configureEach {
            dependencies {
                api(libs.room.runtime)
                api(libs.datastore.preferences)
                implementation(libs.kotlinx.serialization.json)
            }
        }
        commonMain.dependencies {
            implementation(project(":engine"))
            api(libs.compose.mp.runtime)
            api(libs.compose.mp.ui)
            api(libs.compose.mp.resources)
            api(libs.compose.mp.foundation)
            api(libs.compose.mp.material3)
            api(libs.jb.lifecycle.viewmodel.compose)
            api(libs.jb.lifecycle.runtime.compose)
            api(libs.jb.navigation.compose)
        }
        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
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
        sourceSets.iosMain.dependencies {
            implementation(libs.sqlite.bundled)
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

// Room: schema 7 and its history; the app's migration tests read these files.
room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    add("kspAndroid", libs.room.compiler)
    if (providers.gradleProperty("freeperiod.ios").orNull == "true") {
        add("kspIosArm64", libs.room.compiler)
        add("kspIosSimulatorArm64", libs.room.compiler)
    }
}
