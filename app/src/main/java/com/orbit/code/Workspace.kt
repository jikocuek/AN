package com.orbit.code

import android.content.Context
import java.io.File

class Workspace(ctx: Context) {
    val root: File = File(ctx.filesDir, "workspace")

    init {
        root.mkdirs()
    }

    fun resolve(path: String): File {
        val clean = path.trim().trimStart('/')
        val f = if (clean.isEmpty()) root else File(root, clean)
        val canon = f.canonicalFile
        val rc = root.canonicalFile
        if (canon.path != rc.path && !canon.path.startsWith(rc.path + File.separator)) {
            throw IllegalArgumentException("Path di luar workspace: $path")
        }
        return canon
    }

    fun rel(f: File): String {
        return f.canonicalFile.relativeTo(root.canonicalFile).path
    }

    fun list(dir: File): List<File> {
        val items = dir.listFiles()?.toList() ?: emptyList()
        return items.sortedWith(compareBy<File>({ !it.isDirectory }, { it.name.lowercase() }))
    }

    fun allFiles(): List<File> {
        return root.walkTopDown().filter { it.isFile }.sortedBy { it.path }.toList()
    }

    fun read(path: String): String {
        val f = resolve(path)
        if (!f.isFile) throw IllegalArgumentException("File tidak ada: $path")
        if (f.length() > 1_000_000L) throw IllegalArgumentException("File terlalu besar (>1 MB): $path")
        return f.readText()
    }

    fun write(path: String, content: String) {
        val f = resolve(path)
        f.parentFile?.mkdirs()
        f.writeText(content)
    }

    fun seedIfEmpty() {
        val has = root.listFiles()
        if (has != null && has.isNotEmpty()) return
        write(
            "README.md",
            "# Selamat datang di Orbit Code\n\n" +
                "Ini workspace kamu. Buat file di tab Berkas, edit di tab Editor,\n" +
                "atau minta agen membuatkannya di tab Agen.\n"
        )
        write(
            "contoh/halo.txt",
            "Halo dari Orbit Code!\n"
        )
    }
}
