package com.todokanai.composepracticenew.datasource

import org.junit.Assume.assumeTrue
import java.io.File
import java.io.IOException
import java.nio.file.Files

internal fun assumeSymlink(link: File, target: File) {
    val created = try {
        Files.createSymbolicLink(link.toPath(), target.toPath())
        true
    } catch (e: IOException) {
        false
    } catch (e: UnsupportedOperationException) {
        false
    }
    assumeTrue(created)
}
