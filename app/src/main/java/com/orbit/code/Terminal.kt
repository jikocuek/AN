package com.orbit.code

import java.io.File

class Terminal(private val ws: Workspace) {
    var cwd: String = ""

    fun prompt(): String = "orbit:/" + cwd + "$ "

    private fun p(a: String): String {
        if (a.startsWith("/")) return a
        return if (cwd.isEmpty()) a else "$cwd/$a"
    }

    private fun tokenize(line: String): List<String> {
        val out = ArrayList<String>()
        val sb = StringBuilder()
        var quote = 0.toChar()
        var has = false
        for (ch in line) {
            if (quote != 0.toChar()) {
                if (ch == quote) quote = 0.toChar() else sb.append(ch)
            } else if (ch == '"' || ch == '\'') {
                quote = ch
                has = true
            } else if (ch.isWhitespace()) {
                if (sb.isNotEmpty() || has) {
                    out.add(sb.toString())
                    sb.setLength(0)
                    has = false
                }
            } else {
                sb.append(ch)
            }
        }
        if (sb.isNotEmpty() || has) out.add(sb.toString())
        return out
    }

    fun run(line: String): String {
        val parts = tokenize(line.trim())
        if (parts.isEmpty()) return ""
        val cmd = parts[0]
        val args = parts.drop(1)
        return try {
            exec(cmd, args)
        } catch (e: Exception) {
            cmd + ": " + (e.message ?: e.toString())
        }
    }

    private fun exec(cmd: String, args: List<String>): String {
        when (cmd) {
            "help" -> return "Perintah: help pwd ls cd cat tree mkdir touch rm mv cp echo grep clear\n" +
                "Bukan shell Linux sungguhan: tidak ada npm, pip, git, atau node."
            "pwd" -> return "/" + cwd
            "ls" -> {
                val d = ws.resolve(if (args.isEmpty()) cwd else p(args[0]))
                if (d.isFile) return d.name
                if (!d.isDirectory) return "ls: tidak ada"
                val items = ws.list(d)
                if (items.isEmpty()) return "(kosong)"
                return items.joinToString("\n") { if (it.isDirectory) it.name + "/" else it.name }
            }
            "cd" -> {
                if (args.isEmpty()) {
                    cwd = ""
                    return ""
                }
                val d = ws.resolve(p(args[0]))
                if (!d.isDirectory) return "cd: bukan folder: " + args[0]
                cwd = ws.rel(d)
                return ""
            }
            "cat" -> {
                if (args.isEmpty()) return "cat: butuh nama file"
                return args.joinToString("\n") { ws.read(p(it)) }
            }
            "tree" -> {
                val d = ws.resolve(if (args.isEmpty()) cwd else p(args[0]))
                val sb = StringBuilder("/" + ws.rel(d) + "\n")
                tree(d, "", sb)
                return sb.toString().trimEnd()
            }
            "mkdir" -> {
                val names = args.filter { !it.startsWith("-") }
                if (names.isEmpty()) return "mkdir: butuh nama folder"
                for (n in names) ws.resolve(p(n)).mkdirs()
                return ""
            }
            "touch" -> {
                if (args.isEmpty()) return "touch: butuh nama file"
                for (n in args) {
                    val f = ws.resolve(p(n))
                    f.parentFile?.mkdirs()
                    if (!f.exists()) f.writeText("")
                }
                return ""
            }
            "rm" -> {
                val recursive = args.any { it == "-r" || it == "-rf" || it == "-fr" }
                val names = args.filter { !it.startsWith("-") }
                if (names.isEmpty()) return "rm: butuh nama file"
                for (n in names) {
                    val f = ws.resolve(p(n))
                    if (f.canonicalPath == ws.root.canonicalPath) return "rm: tidak boleh menghapus root"
                    if (!f.exists()) return "rm: tidak ada: $n"
                    if (f.isDirectory && !recursive) return "rm: $n adalah folder (pakai -r)"
                    f.deleteRecursively()
                }
                return ""
            }
            "mv", "cp" -> {
                if (args.size < 2) return "$cmd: butuh sumber dan tujuan"
                val src = ws.resolve(p(args[0]))
                var dst = ws.resolve(p(args[1]))
                if (!src.exists()) return "$cmd: tidak ada: " + args[0]
                if (dst.isDirectory) dst = ws.resolve(ws.rel(dst) + "/" + src.name)
                dst.parentFile?.mkdirs()
                if (cmd == "mv") {
                    if (!src.renameTo(dst)) return "mv: gagal memindahkan"
                } else {
                    if (src.isDirectory) src.copyRecursively(dst, true) else src.copyTo(dst, true)
                }
                return ""
            }
            "echo" -> {
                var idx = args.indexOf(">>")
                var append = true
                if (idx < 0) {
                    idx = args.indexOf(">")
                    append = false
                }
                if (idx < 0) return args.joinToString(" ")
                val text = args.subList(0, idx).joinToString(" ")
                if (idx + 1 >= args.size) return "echo: butuh nama file setelah >"
                val f = ws.resolve(p(args[idx + 1]))
                f.parentFile?.mkdirs()
                if (append) f.appendText(text + "\n") else f.writeText(text + "\n")
                return ""
            }
            "grep" -> {
                if (args.isEmpty()) return "grep: butuh pola"
                val pat = args[0].lowercase()
                val base = if (args.size > 1) ws.resolve(p(args[1])) else ws.resolve(cwd)
                val files = if (base.isFile) listOf(base) else base.walkTopDown().filter { it.isFile }.toList()
                val out = ArrayList<String>()
                for (f in files) {
                    if (f.length() > 1_000_000L) continue
                    var n = 0
                    for (line in f.readLines()) {
                        n++
                        if (line.lowercase().contains(pat)) out.add(ws.rel(f) + ":" + n + ": " + line)
                        if (out.size >= 200) break
                    }
                }
                return if (out.isEmpty()) "(tidak ada hasil)" else out.joinToString("\n")
            }
        }
        return "$cmd: perintah tidak dikenal (ketik help)"
    }

    private fun tree(dir: File, prefix: String, sb: StringBuilder) {
        val items = ws.list(dir)
        for ((i, f) in items.withIndex()) {
            val last = i == items.size - 1
            sb.append(prefix).append(if (last) "└── " else "├── ").append(f.name)
            if (f.isDirectory) sb.append("/")
            sb.append("\n")
            if (f.isDirectory) tree(f, prefix + (if (last) "    " else "│   "), sb)
        }
    }
}
