package com.xfont.app

import android.app.Application
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File

class XFontApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // Clear any leftover temporary Google Fonts preview cache from previous sessions
        CoroutineScope(Dispatchers.IO).launch {
            try {
                File(cacheDir, "gf_full_preview").deleteRecursively()
            } catch (_: Exception) {}
            try {
                if (!Python.isStarted()) {
                    Python.start(AndroidPlatform(this@XFontApplication))
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
}
