import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget
import org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeSimulatorTest

plugins {
    id("org.jetbrains.kotlin.multiplatform")
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    jvm {
        compilerOptions.jvmTarget.set(JvmTarget.JVM_17)
    }

    // A second platform enables common metadata compilation on Windows without Kotlin/Native.
    if (providers.gradleProperty("freeperiod.checkCommonMetadata").orNull == "true") {
        js { nodejs() }
    }

    sourceSets {
        commonMain.dependencies {
            api(libs.kotlinx.datetime)
            implementation(libs.kotlinx.serialization.json)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
        jvmTest.dependencies {
            implementation(kotlin("test-junit"))
        }
    }

    if (providers.gradleProperty("freeperiod.ios").orNull == "true") {
        iosArm64().configureCryptoBridge("iphoneos", "arm64-apple-ios16.0")
        iosSimulatorArm64().configureCryptoBridge("iphonesimulator", "arm64-apple-ios16.0-simulator")
    }
}

// Use Java 17 bytecode on both the development JDK and F-Droid's newer JDK.
tasks.withType<JavaCompile>().configureEach {
    options.release.set(17)
}

val goldenDirectory = rootProject.layout.projectDirectory.dir("fixtures/golden")
tasks.named<Test>("jvmTest") {
    inputs.dir(goldenDirectory)
}
tasks.withType<KotlinNativeSimulatorTest>().configureEach {
    inputs.dir(goldenDirectory)
    environment("SIMCTL_CHILD_FREEPERIOD_GOLDEN_DIR", goldenDirectory.asFile.absolutePath)
}

fun KotlinNativeTarget.configureCryptoBridge(sdk: String, swiftTarget: String) {
    val swiftSource = layout.projectDirectory.file("src/iosMain/swift/FreePeriodCrypto.swift")
    val bridgeDir = layout.buildDirectory.dir("cryptoKit/$name").get().asFile
    val header = bridgeDir.resolve("FreePeriodCrypto-Swift.h")
    val archive = bridgeDir.resolve("libFreePeriodCrypto.a")
    val sdkPath = providers.exec {
        commandLine("xcrun", "--sdk", sdk, "--show-sdk-path")
    }.standardOutput.asText.get().trim()
    val swiftCompiler = providers.exec {
        commandLine("xcrun", "--sdk", sdk, "--find", "swiftc")
    }.standardOutput.asText.get().trim()
    val swiftLibs = file(swiftCompiler).parentFile.parentFile.resolve("lib/swift/$sdk")

    val buildBridge = tasks.register<Exec>("buildCryptoKit${name.replaceFirstChar { it.uppercaseChar() }}") {
        inputs.file(swiftSource)
        outputs.files(header, archive)
        doFirst { bridgeDir.mkdirs() }
        commandLine(
            swiftCompiler, "-sdk", sdkPath, "-target", swiftTarget, "-swift-version", "5", "-parse-as-library",
            "-module-name", "FreePeriodCrypto", "-emit-library", "-static", "-o", archive,
            "-emit-objc-header", "-emit-objc-header-path", header, swiftSource.asFile,
        )
    }

    val cryptoKit = compilations.getByName("main").cinterops.create("cryptoKit") {
        definitionFile.set(layout.projectDirectory.file("src/iosMain/cinterop/cryptoKit.def"))
        includeDirs(bridgeDir)
        extraOpts("-libraryPath", bridgeDir.absolutePath)
        // The interop library carries the Swift archive and linker options to consumers such as :shared.
        linkerOpts(
            "-ObjC", "-framework", "CryptoKit",
            "-L$swiftLibs", "-L$sdkPath/usr/lib/swift", "-rpath", "/usr/lib/swift",
        )
    }
    tasks.configureEach {
        if (name == cryptoKit.interopProcessingTaskName) {
            dependsOn(buildBridge)
            inputs.files(header, archive)
        }
    }

    binaries.configureEach {
        freeCompilerArgs += "-Xoverride-konan-properties=osVersionMin.${konanTarget.name}=16.0"
    }
}
