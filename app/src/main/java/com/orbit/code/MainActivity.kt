package com.orbit.code

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity(), AgentRunner.Listener {
    lateinit var ws: Workspace
    lateinit var prefs: Prefs
    lateinit var agent: AgentRunner

    private lateinit var content: FrameLayout
    private lateinit var filesPage: FilesPage
    private lateinit var editorPage: EditorPage
    private lateinit var agentPage: AgentPage
    private lateinit var terminalPage: TerminalPage
    private lateinit var settingsPage: SettingsPage
    private lateinit var pages: List<View>
    private val tabViews = ArrayList<TextView>()
    private var pageIndex = -1

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ws = Workspace(this)
        ws.seedIfEmpty()
        prefs = Prefs(this)
        agent = AgentRunner(this, ws, prefs, this)

        filesPage = FilesPage(this)
        editorPage = EditorPage(this)
        agentPage = AgentPage(this)
        terminalPage = TerminalPage(this)
        settingsPage = SettingsPage(this)
        pages = listOf(filesPage, editorPage, agentPage, terminalPage, settingsPage)

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(C.bg)
        root.fitsSystemWindows = true

        content = FrameLayout(this)
        root.addView(content, lp(MATCH, 0, 1f))

        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.setBackgroundColor(C.panel)
        val names = listOf("Berkas", "Editor", "Agen", "Terminal", "Setelan")
        for ((i, n) in names.withIndex()) {
            val t = tv(n, 12f, C.dim)
            t.gravity = Gravity.CENTER
            t.setPadding(0, dp(14), 0, dp(14))
            t.setOnClickListener { showPage(i) }
            tabViews.add(t)
            bar.addView(t, lp(0, WRAP, 1f))
        }
        root.addView(bar, lp(MATCH, WRAP))
        setContentView(root)

        showPage(if (prefs.apiKey.isBlank()) 4 else 2)
    }

    fun showPage(i: Int) {
        if (pageIndex == 4 && i != 4) settingsPage.commit()
        pageIndex = i
        content.removeAllViews()
        content.addView(pages[i], FrameLayout.LayoutParams(MATCH, MATCH))
        for ((idx, t) in tabViews.withIndex()) {
            t.setTextColor(if (idx == i) C.accent else C.dim)
        }
        if (i == 0) filesPage.refresh()
    }

    fun openFile(path: String) {
        editorPage.openFile(path)
        showPage(1)
    }

    fun filesChanged() {
        filesPage.refresh()
        editorPage.onFilesChanged()
    }

    override fun onLog(kind: String, text: String) {
        agentPage.addLog(kind, text)
    }

    override fun onFilesChanged() {
        filesChanged()
    }

    override fun onState(running: Boolean) {
        agentPage.setRunning(running)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (pageIndex != 2 && pageIndex != -1) {
            showPage(2)
        } else {
            super.onBackPressed()
        }
    }
}
