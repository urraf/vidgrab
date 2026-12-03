package com.vidgrab.app.data

import android.content.Context
import android.webkit.CookieManager
import com.vidgrab.app.util.Urls
import java.io.File

/**
 * Optional sign-in for sites that hide some posts behind a login (mostly Instagram).
 * The user logs in inside a WebView; we export that site's cookies to a Netscape
 * cookies.txt file that yt-dlp reads. Nothing ever leaves the phone.
 */
enum class Account(
    val label: String,
    val loginUrl: String,
    val cookieUrls: List<String>,
    val domains: List<String>,
    val sessionCookie: String,
    val hosts: List<String>,
) {
    Instagram(
        "Instagram", "https://www.instagram.com/accounts/login/",
        listOf("https://www.instagram.com"), listOf(".instagram.com"), "sessionid",
        listOf("instagram.com"),
    ),
    X(
        "X (Twitter)", "https://x.com/i/flow/login",
        listOf("https://x.com"), listOf(".x.com", ".twitter.com"), "auth_token",
        listOf("x.com", "twitter.com"),
    ),
    Facebook(
        "Facebook", "https://www.facebook.com/login/",
        listOf("https://www.facebook.com"), listOf(".facebook.com"), "c_user",
        listOf("facebook.com", "fb.watch"),
    );
}

object CookieStore {
    private fun file(context: Context, account: Account) =
        File(context.filesDir, "cookies/${account.name}.txt")

    fun isSignedIn(context: Context, account: Account) = file(context, account).exists()

    private fun readPairs(account: Account): List<Pair<String, String>> {
        val cm = CookieManager.getInstance()
        cm.flush()
        return account.cookieUrls.mapNotNull { cm.getCookie(it) }
            .flatMap { it.split(";") }
            .map { it.trim() }
            .filter { it.contains('=') }
            .map { it.substringBefore('=') to it.substringAfter('=') }
            .distinctBy { it.first }
    }

    fun hasSession(account: Account) = readPairs(account).any { it.first == account.sessionCookie }

    /** Saves the WebView cookies for [account]. Returns false if the user isn't logged in. */
    fun export(context: Context, account: Account): Boolean {
        val pairs = readPairs(account)
        if (pairs.none { it.first == account.sessionCookie }) return false
        val expiry = System.currentTimeMillis() / 1000 + 365L * 24 * 3600
        val text = buildString {
            append("# Netscape HTTP Cookie File\n")
            for (domain in account.domains) for ((name, value) in pairs) {
                append(domain).append("\tTRUE\t/\tTRUE\t").append(expiry)
                    .append('\t').append(name).append('\t').append(value).append('\n')
            }
        }
        val f = file(context, account)
        f.parentFile?.mkdirs()
        f.writeText(text)
        return true
    }

    fun signOut(context: Context, account: Account) {
        file(context, account).delete()
        val cm = CookieManager.getInstance()
        for (url in account.cookieUrls) for ((name, _) in readPairs(account)) {
            for (domain in account.domains) {
                cm.setCookie(url, "$name=; Domain=$domain; Path=/; Expires=Thu, 01 Jan 1970 00:00:00 GMT")
            }
        }
        cm.flush()
    }

    /** Cookie file to use for [url], if the user signed in to that site. */
    fun forUrl(context: Context, url: String): File? {
        val host = Urls.host(url)
        val account = Account.entries.firstOrNull { acc -> acc.hosts.any { host == it || host.endsWith(".$it") } }
            ?: return null
        return file(context, account).takeIf { it.exists() }
    }
}
