package com.orbit.code

import org.json.JSONArray
import org.json.JSONObject

object Tools {
    private fun prop(type: String, desc: String): JSONObject {
        return JSONObject().put("type", type).put("description", desc)
    }

    private fun decl(name: String, desc: String, props: JSONObject, required: List<String>): JSONObject {
        val params = JSONObject().put("type", "OBJECT").put("properties", props)
        if (required.isNotEmpty()) params.put("required", JSONArray(required))
        return JSONObject().put("name", name).put("description", desc).put("parameters", params)
    }

    fun declarations(): JSONArray {
        val d = JSONArray()
        d.put(
            decl(
                "list_directory", "Daftar isi sebuah folder di workspace (default: root).",
                JSONObject().put("path", prop("STRING", "Path folder, kosong untuk root")), emptyList()
            )
        )
        d.put(
            decl(
                "search_directory", "Cari teks di dalam file-file workspace (tanpa membedakan huruf besar/kecil).",
                JSONObject()
                    .put("query", prop("STRING", "Teks yang dicari"))
                    .put("path", prop("STRING", "Batasi ke folder/file ini (opsional)")),
                listOf("query")
            )
        )
        d.put(
            decl(
                "find_file", "Cari file berdasarkan nama. Boleh memakai * sebagai wildcard.",
                JSONObject().put("pattern", prop("STRING", "Bagian nama file atau pola glob")), listOf("pattern")
            )
        )
        d.put(
            decl(
                "view_file", "Lihat isi file dengan nomor baris. Bisa dibatasi dengan start_line dan end_line.",
                JSONObject()
                    .put("path", prop("STRING", "Path file"))
                    .put("start_line", prop("INTEGER", "Baris awal (mulai 1)"))
                    .put("end_line", prop("INTEGER", "Baris akhir")),
                listOf("path")
            )
        )
        d.put(
            decl(
                "create_file", "Buat file baru dengan isi lengkap (folder dibuat otomatis). Gagal bila file sudah ada kecuali overwrite=true.",
                JSONObject()
                    .put("path", prop("STRING", "Path file"))
                    .put("content", prop("STRING", "Isi lengkap file"))
                    .put("overwrite", prop("BOOLEAN", "Timpa bila sudah ada")),
                listOf("path", "content")
            )
        )
        d.put(
            decl(
                "edit_file", "Ubah file yang ada dengan mengganti old_string dengan new_string. old_string harus unik kecuali replace_all=true.",
                JSONObject()
                    .put("path", prop("STRING", "Path file"))
                    .put("old_string", prop("STRING", "Teks yang diganti, persis seperti di file"))
                    .put("new_string", prop("STRING", "Teks pengganti"))
                    .put("replace_all", prop("BOOLEAN", "Ganti semua kemunculan")),
                listOf("path", "old_string", "new_string")
            )
        )
        d.put(
            decl(
                "run_command", "Jalankan perintah terminal mini: ls, cat, cd, pwd, tree, mkdir, touch, rm [-r], mv, cp, echo, grep. Bukan shell Linux sungguhan.",
                JSONObject().put("command", prop("STRING", "Perintah")), listOf("command")
            )
        )
        d.put(
            decl(
                "ask_question", "Tanya pengguna saat butuh klarifikasi. Berikan options bila jawabannya pilihan terbatas.",
                JSONObject()
                    .put("question", prop("STRING", "Pertanyaan"))
                    .put(
                        "options",
                        JSONObject().put("type", "ARRAY").put("items", JSONObject().put("type", "STRING"))
                            .put("description", "Pilihan jawaban (opsional)")
                    ),
                listOf("question")
            )
        )
        d.put(
            decl(
                "read_url_content", "Ambil dan baca isi teks dari sebuah URL http(s).",
                JSONObject().put("url", prop("STRING", "URL lengkap")), listOf("url")
            )
        )
        val stepItem = JSONObject().put("type", "OBJECT").put(
            "properties",
            JSONObject().put("title", JSONObject().put("type", "STRING")).put("done", JSONObject().put("type", "BOOLEAN"))
        ).put("required", JSONArray(listOf("title")))
        d.put(
            decl(
                "update_plan", "Tampilkan atau perbarui daftar rencana tugas untuk pengguna.",
                JSONObject().put("steps", JSONObject().put("type", "ARRAY").put("items", stepItem)), listOf("steps")
            )
        )
        d.put(
            decl(
                "finish", "Akhiri tugas dan kembalikan ringkasan hasil akhir.",
                JSONObject().put("summary", prop("STRING", "Ringkasan hasil")), listOf("summary")
            )
        )
        return JSONArray().put(JSONObject().put("functionDeclarations", d))
    }
}
