import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("org.jetbrains.kotlin.multiplatform")
}

kotlin {
    jvm {
        compilerOptions.jvmTarget.set(JvmTarget.JVM_17)
    }

    sourceSets {
        commonMain.dependencies {
            implementation(project(":engine"))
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

tasks.withType<JavaCompile>().configureEach {
    options.release.set(17)
}
