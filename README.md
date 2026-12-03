<p align="center">
  <img src="website/assets/mark.svg" width="72" alt="VidGrab logo">
</p>

<h1 align="center">VidGrab</h1>

<p align="center">
  On-device video and music downloader for Android.<br>
  YouTube, Instagram, X and 1000+ other sites. Up to 4K, MP3, playlists. No server.
</p>

<p align="center">
  <a href="https://github.com/urraf/vidgrab/releases/latest/download/VidGrab.apk"><b>Download APK</b></a> ·
  <a href="https://vidgrab.nahraf.tech">Website</a> ·
  <a href="https://github.com/urraf/vidgrab/releases">All releases</a>
</p>

<p align="center">
  <img src="docs/demo.gif" width="300" alt="Sharing a YouTube link to VidGrab, picking 720p and downloading it over 16 connections">
</p>

## Screenshots

<table>
  <tr>
    <td><img src="website/assets/screens/result.webp" width="200" alt="Home"></td>
    <td><img src="website/assets/screens/qualities.webp" width="200" alt="Qualities with size and time"></td>
    <td><img src="website/assets/screens/audio.webp" width="200" alt="Audio formats"></td>
    <td><img src="website/assets/screens/downloading.webp" width="200" alt="Downloading over 16 connections"></td>
  </tr>
  <tr>
    <td align="center">Home</td>
    <td align="center">Qualities</td>
    <td align="center">Audio only</td>
    <td align="center">Downloading</td>
  </tr>
  <tr>
    <td><img src="website/assets/screens/lookup.webp" width="200" alt="Instant preview while looking up"></td>
    <td><img src="website/assets/screens/paused.webp" width="200" alt="Paused download"></td>
    <td><img src="website/assets/screens/history.webp" width="200" alt="History"></td>
    <td><img src="website/assets/screens/settings.webp" width="200" alt="Settings"></td>
  </tr>
  <tr>
    <td align="center">Instant preview</td>
    <td align="center">Paused</td>
    <td align="center">History</td>
    <td align="center">Settings</td>
  </tr>
</table>

## Features

- Every available quality: 144p, 1080p, 1440p, 4K, 8K (when the site has it)
- MP3 (320 / 192 / 128 kbps, with cover art) or M4A (original audio, no conversion)
- Whole playlists and channels, pick the items you want
- Shows up in the **Share** menu of YouTube, Instagram, X and browsers: share, pick a quality, done
- Each file downloads in 16 parts at once (aria2c). On a 245 MB file that took 25 s instead of 40 s on one connection
- YouTube lookups take about 4 s instead of about 12 s (a client that needs no JavaScript challenge), and the download reuses that lookup instead of repeating it
- Pause and resume, even after the app is closed. Live "X MB of Y MB · speed · time left"
- Shows how long each quality will take before you download, learned from this phone's real speed on Wi-Fi and mobile data
- Up to 5 downloads at once, in the background, with a progress notification
- Saves to **Movies/VidGrab**, **Music/VidGrab**, **Pictures/VidGrab** (visible in Gallery and music apps)
- Optional Instagram / X / Facebook sign-in (in-app browser) for login-only posts. The login stays on the phone
- The engine (yt-dlp) updates itself daily, so sites keep working when they change

## How it works

The APK bundles [youtubedl-android](https://github.com/JunkFood02/youtubedl-android):
Python + **yt-dlp**, **FFmpeg** (merging 4K video and audio, MP3 conversion) and **aria2c**.
Everything runs as local processes on the phone.

```
app/src/main/java/com/vidgrab/app/
├── engine/      Engine (init + yt-dlp updates), Extractor (formats), MediaParser, ErrorText
├── download/    DownloadManager (queue, pause/resume), RequestBuilder (yt-dlp args),
│                ProgressTracker, AriaProgress, SpeedEstimate, MediaSaver (MediaStore),
│                DownloadService (foreground), Notifier
├── data/        Prefs, CookieStore (optional site sign-in)
└── ui/          Compose screens: Home, Downloads, Settings, Login
website/         vidgrab.nahraf.tech (static HTML/CSS/JS)
```

## Build

Requirements: JDK 17+ and the Android SDK (compileSdk 36).

```bash
./gradlew assembleRelease
```

APKs land in `app/build/outputs/apk/release/`:

| File | For |
|---|---|
| `VidGrab-1.0.0.apk` | almost every phone from the last ~8 years (**use this**) |
| `VidGrab-1.0.0-32bit.apk` | old 32-bit phones |
| `VidGrab-1.0.0-universal.apk` | any device (bigger) |
| `VidGrab-1.0.0-x86_64.apk` | emulators and Chromebooks |

Install: `adb install app/build/outputs/apk/release/VidGrab-1.0.0.apk`
or copy the APK to the phone and open it (allow "Install unknown apps").

Signing: release builds use the key named by `VIDGRAB_STORE_FILE`, `VIDGRAB_STORE_PASSWORD`,
`VIDGRAB_KEY_ALIAS` and `VIDGRAB_KEY_PASSWORD` in `~/.gradle/gradle.properties`. Without
them, they fall back to the debug key so anyone can build and sideload.

Requires Android 10+.

## Notes

- First launch takes a few seconds: the engine unpacks and fetches the latest yt-dlp.
- If a site stops working: Settings → Engine → **Update**.
- VidGrab is not affiliated with YouTube, Instagram, X or any other site.
  Download only content you have the right to save, and respect each platform's terms.
