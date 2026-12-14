package org.freeperiod.app.data

import java.io.File

internal fun goldenFixture(path: String): File =
    generateSequence(File("").absoluteFile) { it.parentFile }
        .first { it.resolve("settings.gradle.kts").isFile }.resolve("fixtures/golden/$path")
