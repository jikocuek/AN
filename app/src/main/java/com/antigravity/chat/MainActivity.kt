package com.antigravity.chat

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.os.Bundle

class MainActivity : Activity() {
    lateinit var prefs: Prefs
    lateinit var store: ChatStore
    lateinit var screen: ChatScreen
    private var sheet: SettingsSheet? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK
        prefs = Prefs(this)
        store = ChatStore(this)
        screen = ChatScreen(this)
        screen.fitsSystemWindows = true
        setContentView(screen)
        if (prefs.apiKey.isBlank()) {
            screen.postDelayed({ openSettings() }, 450)
        }
    }

    fun openSettings() {
        if (sheet != null) return
        val s = SettingsSheet(this) {
            sheet = null
            screen.onSettingsChanged()
        }
        sheet = s
        s.show()
    }

    fun copy(text: String, message: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Antigravity", text))
        screen.flash(message)
    }

    override fun onDestroy() {
        screen.shutdown()
        super.onDestroy()
    }
}
