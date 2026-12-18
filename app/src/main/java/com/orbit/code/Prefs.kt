package com.orbit.code

import android.content.Context

class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("orbit", Context.MODE_PRIVATE)

    var apiKey: String
        get() = sp.getString("apiKey", "") ?: ""
        set(v) { sp.edit().putString("apiKey", v).apply() }

    var model: String
        get() = sp.getString("model", "gemini-flash-latest") ?: "gemini-flash-latest"
        set(v) { sp.edit().putString("model", v).apply() }

    var autonomous: Boolean
        get() = sp.getBoolean("autonomous", false)
        set(v) { sp.edit().putBoolean("autonomous", v).apply() }

    var askRun: Boolean
        get() = sp.getBoolean("askRun", true)
        set(v) { sp.edit().putBoolean("askRun", v).apply() }

    var maxSteps: Int
        get() = sp.getInt("maxSteps", 25)
        set(v) { sp.edit().putInt("maxSteps", v).apply() }

    var systemInstructions: String
        get() = sp.getString("systemInstructions", "") ?: ""
        set(v) { sp.edit().putString("systemInstructions", v).apply() }
}
