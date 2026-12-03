package com.vidgrab.app.ui.login

import android.annotation.SuppressLint
import android.app.Activity
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.vidgrab.app.data.Account
import com.vidgrab.app.data.CookieStore
import com.vidgrab.app.ui.theme.Success
import com.vidgrab.app.ui.theme.VidGrabTheme

/** In-app browser to sign in to a site so login-only posts can be downloaded. */
class LoginActivity : ComponentActivity() {
    companion object {
        const val EXTRA_ACCOUNT = "account"
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val account = runCatching { Account.valueOf(intent.getStringExtra(EXTRA_ACCOUNT)!!) }.getOrElse {
            finish(); return
        }

        setContent {
            VidGrabTheme {
                var loading by remember { mutableStateOf(true) }
                var signedIn by remember { mutableStateOf(false) }
                var webView by remember { mutableStateOf<WebView?>(null) }

                BackHandler {
                    val wv = webView
                    if (wv != null && wv.canGoBack()) wv.goBack() else finish()
                }

                Scaffold(
                    topBar = {
                        TopAppBar(
                            title = { Text("Sign in to ${account.label}") },
                            navigationIcon = { IconButton(onClick = { finish() }) { Icon(Icons.Rounded.Close, "Close") } },
                            actions = {
                                Button(onClick = { save(account) }, modifier = Modifier.padding(end = 8.dp)) { Text("Done") }
                            },
                        )
                    },
                ) { padding ->
                    Column(Modifier.fillMaxSize().padding(padding)) {
                        if (signedIn) {
                            Text(
                                "✓ Signed in. Tap Done to save.",
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.fillMaxWidth().background(Success).padding(12.dp),
                            )
                        }
                        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { ctx ->
                                WebView(ctx).apply {
                                    settings.javaScriptEnabled = true
                                    settings.domStorageEnabled = true
                                    CookieManager.getInstance().setAcceptCookie(true)
                                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                                    webViewClient = object : WebViewClient() {
                                        override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                                            loading = true
                                        }

                                        override fun onPageFinished(view: WebView?, url: String?) {
                                            loading = false
                                            signedIn = CookieStore.hasSession(account)
                                        }
                                    }
                                    loadUrl(account.loginUrl)
                                    webView = this
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    private fun save(account: Account) {
        if (CookieStore.export(this, account)) {
            Toast.makeText(this, "Signed in to ${account.label}", Toast.LENGTH_SHORT).show()
            setResult(Activity.RESULT_OK)
            finish()
        } else {
            Toast.makeText(this, "Finish signing in first", Toast.LENGTH_SHORT).show()
        }
    }
}
