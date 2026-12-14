import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget

plugins {
    // The root Kotlin JVM plugin already provides this plugin at the catalog's Kotlin version.
    id("org.jetbrains.kotlin.multiplatform")
}

kotlin {
    jvm {
        compilerOptions.jvmTarget.set(JvmTarget.JVM_17)
    }

    sourceSets {
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
        jvmTest.dependencies {
            implementation(project(":engine"))
        }
    }

    if (providers.gradleProperty("freeperiod.ios").orNull == "true") {
        iosArm64().configureCryptoBridge("iphoneos", "arm64-apple-ios16.0")
        iosSimulatorArm64().configureCryptoBridge("iphonesimulator", "arm64-apple-ios16.0-simulator")
    }
}

// Match the existing engine's JVM bytecode target even when Gradle runs on a newer JDK.
tasks.withType<JavaCompile>().configureEach {
    sourceCompatibility = "17"
    targetCompatibility = "17"
    options.release.set(17)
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
    }
    tasks.configureEach {
        if (name == cryptoKit.interopProcessingTaskName) {
            dependsOn(buildBridge)
            inputs.file(header)
        }
    }

    binaries.framework {
        baseName = "FreePeriodShared"
    }
    binaries.configureEach {
        freeCompilerArgs += "-Xoverride-konan-properties=osVersionMin.${konanTarget.name}=16.0"
        // The archive contains an Objective-C class that Kotlin can look up at runtime.
        linkerOpts(
            "-force_load", archive.absolutePath,
            "-framework", "CryptoKit",
            "-L$swiftLibs", "-L$sdkPath/usr/lib/swift", "-rpath", "/usr/lib/swift",
        )
        linkTaskProvider.configure {
            dependsOn(buildBridge)
            inputs.file(archive)
        }
    }
}
