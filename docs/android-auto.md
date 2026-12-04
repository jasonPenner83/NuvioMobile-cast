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

## Not in this milestone

- Torrent/P2P, YouTube and external-only streams. They're hidden in the car stream list.
- Resume points and watch progress sync. Subtitles and audio track picking.
- Continue Watching and Library rows on the car home screen.
