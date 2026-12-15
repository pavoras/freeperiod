package org.freeperiod.engine.golden

import java.io.File

internal val goldenDirectory: File
    get() = generateSequence(File("").absoluteFile) { it.parentFile }
        .first { it.resolve("settings.gradle.kts").isFile }.resolve("fixtures/golden")

internal actual fun readGolden(path: String): ByteArray = goldenDirectory.resolve(path).readBytes()
