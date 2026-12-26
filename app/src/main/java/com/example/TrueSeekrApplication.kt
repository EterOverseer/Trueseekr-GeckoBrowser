package com.example

import android.app.Application
import com.example.browser.AdFilterController
import com.example.crash.CrashRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class TrueSeekrApplication : Application() {
    val appBackgroundScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        CrashRecorder.install(this)
        AdFilterController.getInstance(this)
    }
}
