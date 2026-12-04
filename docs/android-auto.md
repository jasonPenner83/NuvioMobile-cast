# Nuvio-aa: Android Auto (sideload only)

The `full` Android build includes an Android Auto car app. It lets you browse your addon
catalogs, search, pick an episode and a stream, and play it on the car screen.

**This build is sideload-only.** Google Play doesn't allow video in Android Auto. Video only plays
while you're parked unless your setup unlocks it.

## How it works

- `NuvioCarAppService` declares the **navigation** category. Android Auto gives navigation apps
  a full-screen drawing surface (meant for maps). `CarVideoSurface` hands that surface to
  ExoPlayer (`CarPlayer`).
- Browse and search use car list and search templates built on the app's own addon code
  (`fetchCatalogPage`, `MetaDetailsRepository`, `StreamsRepository`,
  `DirectDebridPlaybackResolver`). The car shows the same addons as your active profile on the
  phone.
- Controls: play/pause, back 15 s and forward 30 s are in the map action strip (right side).
  Stop is in the top action strip. Tapping the video also toggles play/pause on screens that
  report taps.
- Video is letterboxed to the car screen with a Media3 `Presentation` effect. If the phone can't
  run the effect, the player retries without it and the video is stretched.

## Car screens

Home (video) → Browse → catalog → episodes (series only) → streams. Search replaces the Browse
and catalog steps. That's at most five screens, which is the host's limit.

## Install

1. Build `:androidApp:assembleFullDebug`, or download the APK artifact from the PR's
   "PR Full Debug Build" check, and install it on the phone.
2. On the phone, open Android Auto settings. Tap the version number 10 times to unlock developer
   settings. Then in the top-right menu choose Developer settings and turn on **Unknown sources**.
3. Open the Nuvio phone app once so your addons and profile are loaded.
4. Connect to the car. Nuvio appears in the Android Auto launcher.

On a head unit that blocks video while driving or blocks taps, use a proxy such as aa-proxy-rs
with its MITM options (for example `video_in_motion` and `remove_tap_restriction`). Ford Sync 3
also needs `legacy = true`.

## Sending videos from a phone

A real Google Cast target isn't possible: only Google-certified Chromecast and Android TV
devices can receive Cast. These two options cover the same idea:

- **Share sheet ("Play on car")**, on the phone running Android Auto. In YouTube, a browser, or
  any app that shares a link, tap Share → *Play on car*. YouTube links are resolved on the phone
  (separate video and audio tracks merged). Direct video links (mp4, m3u8, mkv, webm…) play
  as they are. If Nuvio isn't open on the car yet, the video plays when it opens.
- **Passenger page**, for any phone on the same Wi-Fi as the Android Auto phone (for example the
  aa-proxy-rs Pi's network or the phone's hotspot). While Nuvio is open on the car, the idle
  screen shows an address like `http://192.168.4.23:8765`. Open it in any browser, paste a
  link, and tap *Play on car*. The page also has play/pause, seek and stop buttons. There's no
  login: anyone on that Wi-Fi can use it.

Web pages that aren't YouTube or a direct video file (Netflix, Twitch pages…) are rejected.

## Not in this milestone

- Torrent/P2P, YouTube and external-only streams. They're hidden in the car stream list.
- Resume points and watch progress sync. Subtitles and audio track picking.
- Continue Watching and Library rows on the car home screen.
