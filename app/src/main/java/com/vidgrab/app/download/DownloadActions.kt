package com.vidgrab.app.download

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Buttons on the progress notification. */
class DownloadActions : BroadcastReceiver() {
    companion object {
        const val PAUSE_ALL = "com.vidgrab.app.PAUSE_ALL"
        const val CANCEL_ALL = "com.vidgrab.app.CANCEL_ALL"
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            PAUSE_ALL -> DownloadManager.pauseAll()
            CANCEL_ALL -> DownloadManager.cancelAll()
        }
    }
}
