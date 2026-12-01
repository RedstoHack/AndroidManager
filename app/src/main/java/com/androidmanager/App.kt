package com.androidmanager

import android.app.Application
import com.androidmanager.data.Prefs

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
    }
}
