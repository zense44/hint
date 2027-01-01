package com.jinwoo.jarvispro

import android.app.Application
import com.jinwoo.jarvispro.data.CrashLogger

class JarvisApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashLogger.install(this)
        JarvisRuntime.init(this)
    }
}
