plugins {
    id("org.jetbrains.kotlin.multiplatform")
    alias(spikeLibs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

kotlin {
    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = "FreePeriodSpike"
            freeCompilerArgs += "-Xoverride-konan-properties=osVersionMin.${target.konanTarget.name}=16.0"
        }
    }

    sourceSets.commonMain.dependencies {
        implementation(compose.foundation)
        implementation(compose.material3)
        implementation(compose.ui)
        implementation(compose.components.resources)
        implementation(spikeLibs.navigation.compose)
        implementation(spikeLibs.lifecycle.viewmodel.compose)
        implementation(libs.room.runtime)
        implementation(spikeLibs.sqlite.bundled)
        implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:${libs.versions.coroutines.get()}")
        implementation(libs.kotlinx.serialization.json)
    }
}

dependencies {
    add("kspIosArm64", libs.room.compiler)
    add("kspIosSimulatorArm64", libs.room.compiler)
}

room {
    schemaDirectory(layout.buildDirectory.dir("room-schemas").get().asFile.path)
}

compose.resources {
    packageOfResClass = "org.freeperiod.spike.resources"
}
