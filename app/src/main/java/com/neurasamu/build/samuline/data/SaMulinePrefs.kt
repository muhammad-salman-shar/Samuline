package com.neurasamu.build.samuline.data

import android.content.Context
import android.content.SharedPreferences

class SaMulinePrefs(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("samuline_prefs", Context.MODE_PRIVATE)

    var buttonMode: String
        get() = prefs.getString("button_mode", "MULTI") ?: "MULTI"
        set(v) { prefs.edit().putString("button_mode", v).apply() }

    var liveRender: Boolean
        get() = prefs.getBoolean("live_render", true)
        set(v) { prefs.edit().putBoolean("live_render", v).apply() }

    var extraKeysExpanded: Boolean
        get() = prefs.getBoolean("extra_keys_expanded", false)
        set(v) { prefs.edit().putBoolean("extra_keys_expanded", v).apply() }

    var compatHints: Boolean
        get() = prefs.getBoolean("compat_hints", true)
        set(v) { prefs.edit().putBoolean("compat_hints", v).apply() }

    var fabFloating: Boolean
        get() = prefs.getBoolean("fab_floating", false)
        set(v) { prefs.edit().putBoolean("fab_floating", v).apply() }

    var fabX: Float
        get() = prefs.getFloat("fab_x", -1f)
        set(v) { prefs.edit().putFloat("fab_x", v).apply() }

    var fabY: Float
        get() = prefs.getFloat("fab_y", -1f)
        set(v) { prefs.edit().putFloat("fab_y", v).apply() }

    var termuxHome: String
        get() = prefs.getString("termux_home", "/data/data/com.termux/files/home")
            ?: "/data/data/com.termux/files/home"
        set(v) { prefs.edit().putString("termux_home", v).apply() }

    var prevWorkDir: String
        get() = prefs.getString("prev_work_dir", "") ?: ""
        set(v) { prefs.edit().putString("prev_work_dir", v).apply() }

    var lastBranch: String
        get() = prefs.getString("last_branch", "") ?: ""
        set(v) { prefs.edit().putString("last_branch", v).apply() }

    var recentDirs: List<String>
        get() = prefs.getString("recent_dirs", "")
            ?.split("\n")
            ?.filter { it.isNotBlank() }
            ?: emptyList()
        set(v) {
            prefs.edit().putString("recent_dirs", v.take(8).joinToString("\n")).apply()
        }

    fun addRecentDir(dir: String) {
        if (dir.isBlank()) return
        val cur = recentDirs.toMutableList()
        cur.remove(dir)
        cur.add(0, dir)
        recentDirs = cur
    }

    var ghRepo: String
        get() = prefs.getString("gh_repo", "") ?: ""
        set(v) { prefs.edit().putString("gh_repo", v).apply() }

    var ghWorkflow: String
        get() = prefs.getString("gh_workflow", "") ?: ""
        set(v) { prefs.edit().putString("gh_workflow", v).apply() }

    var autoWatch: Boolean
        get() = prefs.getBoolean("auto_watch", false)
        set(v) { prefs.edit().putBoolean("auto_watch", v).apply() }

    var overlayEnabled: Boolean
        get() = prefs.getBoolean("overlay_enabled", false)
        set(v) { prefs.edit().putBoolean("overlay_enabled", v).apply() }

    var overlayX: Float
        get() = prefs.getFloat("overlay_x", -1f)
        set(v) { prefs.edit().putFloat("overlay_x", v).apply() }

    var overlayY: Float
        get() = prefs.getFloat("overlay_y", -1f)
        set(v) { prefs.edit().putFloat("overlay_y", v).apply() }
}
