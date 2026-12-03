package com.vidgrab.app.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vidgrab.app.download.DownloadManager
import com.vidgrab.app.ui.downloads.DownloadsScreen
import com.vidgrab.app.ui.home.HomeScreen
import com.vidgrab.app.ui.home.HomeViewModel
import com.vidgrab.app.ui.settings.SettingsScreen
import com.vidgrab.app.ui.theme.VidGrabTheme
import com.vidgrab.app.util.Urls
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    companion object {
        const val EXTRA_TAB = "tab"
        const val TAB_HOME = 0
        const val TAB_DOWNLOADS = 1
        const val TAB_SETTINGS = 2
    }

    private val homeVm: HomeViewModel by viewModels()
    private var tab by mutableIntStateOf(TAB_HOME)

    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handleIntent(intent)
        askNotificationPermission()

        setContent {
            VidGrabTheme {
                val snackbar = remember { SnackbarHostState() }
                val scope = rememberCoroutineScope()
                val tasks by DownloadManager.tasks.collectAsStateWithLifecycle()
                val activeCount = tasks.count { it.isActive }

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = MaterialTheme.colorScheme.background,
                    snackbarHost = { SnackbarHost(snackbar) },
                    bottomBar = {
                        NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                            NavigationBarItem(
                                selected = tab == TAB_HOME, onClick = { tab = TAB_HOME },
                                icon = { Icon(Icons.Rounded.Home, null) }, label = { Text("Home") },
                            )
                            NavigationBarItem(
                                selected = tab == TAB_DOWNLOADS, onClick = { tab = TAB_DOWNLOADS },
                                icon = {
                                    BadgedBox(badge = { if (activeCount > 0) Badge(containerColor = MaterialTheme.colorScheme.primary) { Text("$activeCount") } }) {
                                        Icon(Icons.Rounded.Download, null)
                                    }
                                },
                                label = { Text("Downloads") },
                            )
                            NavigationBarItem(
                                selected = tab == TAB_SETTINGS, onClick = { tab = TAB_SETTINGS },
                                icon = { Icon(Icons.Rounded.Settings, null) }, label = { Text("Settings") },
                            )
                        }
                    },
                ) { padding ->
                    AnimatedContent(
                        targetState = tab,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        modifier = Modifier.padding(padding),
                        label = "tabs",
                    ) { current ->
                        when (current) {
                            TAB_HOME -> HomeScreen(homeVm, onQueued = { count ->
                                scope.launch {
                                    val msg = if (count == 1) "Download started" else "$count downloads started"
                                    val r = snackbar.showSnackbar(msg, actionLabel = "View", duration = SnackbarDuration.Short)
                                    if (r == SnackbarResult.ActionPerformed) tab = TAB_DOWNLOADS
                                }
                            })
                            TAB_DOWNLOADS -> DownloadsScreen()
                            else -> SettingsScreen()
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        intent ?: return
        if (intent.hasExtra(EXTRA_TAB)) tab = intent.getIntExtra(EXTRA_TAB, TAB_HOME)
        if (intent.action == Intent.ACTION_SEND && intent.type?.startsWith("text/") == true) {
            val shared = intent.getStringExtra(Intent.EXTRA_TEXT) ?: intent.getStringExtra(Intent.EXTRA_SUBJECT)
            Urls.extract(shared)?.let { url ->
                tab = TAB_HOME
                homeVm.fetch(url)
            }
        }
    }

    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
