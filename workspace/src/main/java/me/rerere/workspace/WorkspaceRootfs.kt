package me.rerere.workspace

import java.io.File

fun File.hasUsableRootfs(): Boolean {
    if (!isDirectory) return false
    val hasShell = listOf(
        "bin/bash",
        "usr/bin/bash",
        "bin/sh",
        "usr/bin/sh",
    ).any { File(this, it).isFile }
    return hasShell
}
