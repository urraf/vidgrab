package com.vidgrab.app

import android.app.Application
import com.vidgrab.app.data.Prefs
import com.vidgrab.app.download.DownloadManager
import com.vidgrab.app.download.Notifier
import com.vidgrab.app.download.SpeedEstimate
import com.vidgrab.app.engine.Engine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class VidGrabApp : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
        Notifier.createChannels(this)
        SpeedEstimate.init(this)
        DownloadManager.init(this)
        Engine.init(this, appScope)
    }
}
