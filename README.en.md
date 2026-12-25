<p align="center">
  <b>English</b> · <a href="README.md">Español</a>
</p>

<p align="center">
  <img src="assets/en/onda-banner.png" alt="Onda — your stickers, with sound" width="100%">
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Platform-Android-3DDC84?logo=android&logoColor=white&style=flat-square" alt="Platform: Android">
  <img src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white&style=flat-square" alt="Kotlin + Jetpack Compose">
  <img src="https://img.shields.io/badge/Status-Design%20%C2%B7%20mockups-FF8A1E?style=flat-square" alt="Status: design and mockups">
  <img src="https://img.shields.io/badge/Price-Free-0B7F6F?style=flat-square" alt="Free">
</p>

<h1 align="center">Onda</h1>

<p align="center"><b>Turn photos, videos and GIFs into WhatsApp sticker packs — with sound.</b></p>

> **Project status:** Android frontend underway. The app (Kotlin + Jetpack Compose) already lives in `app/`: screens, empty states, WhatsApp rules and tests; the media backend (gallery, encoding, WhatsApp bridge) is the next step.

## What is Onda?

Onda is a free Android app, written in Kotlin, that turns the media already on your phone into **WhatsApp sticker packs with optional sound**.

Pick a photo, a video or a GIF, choose exactly which stretch becomes the sticker, and optionally attach a sound clipped to the exact moment. When someone taps the sticker in WhatsApp, it plays.

WhatsApp opened *Sticker Sounds* to third-party sticker packs in December 2026. Onda is built around that: everything runs on-device, there is no account and nothing is uploaded. The interface ships in Spanish and English.

## Screens

<table>
  <tr>
    <td align="center" width="25%"><img src="assets/en/screen-packs.png" alt="Onda home screen with sticker packs" width="200"><br><b>Packs</b><br><sub>Every pack lives on your phone</sub></td>
    <td align="center" width="25%"><img src="assets/en/screen-clip.png" alt="Clip selector for a video or GIF sticker" width="200"><br><b>Clip selector</b><br><sub>Pick the exact stretch of a video or GIF</sub></td>
    <td align="center" width="25%"><img src="assets/en/screen-sound.png" alt="Audio waveform trimmer for sticker sounds" width="200"><br><b>Sound trimmer</b><br><sub>Clip the sound that plays on tap</sub></td>
    <td align="center" width="25%"><img src="assets/en/screen-pack.png" alt="Pack builder with the Add to WhatsApp button" width="200"><br><b>Pack &amp; add</b><br><sub>3–30 stickers, then Add to WhatsApp</sub></td>
  </tr>
</table>

<sub>Mockups of the planned UI (English). The app is designed in Spanish and English from day one.</sub>

## What it does

| Feature | Details |
| --- | --- |
| **Photos → stickers** | Any image becomes a 512 × 512 static WebP sticker (≤ 100 KB), framed with Fit, Fill or background Cutout. |
| **Videos & GIFs → animated stickers** | Trim the clip (≤ 10 s) and convert it to an animated WebP (≤ 500 KB). |
| **Two independent ranges** | A filmstrip picks the stretch of the video or GIF; a separate waveform picks the stretch of the audio. They don't have to match. |
| **Sound on any sticker** | Optional on static and animated stickers alike — the video's own audio track or any audio file on the phone. |
| **Extras** | Text, doodles and background cutout right in the sticker editor. |
| **Pack builder** | 3 to 30 stickers per pack, all static or all animated; emoji tags, auto tray icon and pack versioning. |
| **One-tap Add to WhatsApp** | Onda validates every WhatsApp limit before opening WhatsApp's own confirmation sheet. |
| **Auto-fit engine** | Quality and frame rate are tuned automatically until each sticker fits WhatsApp's size budget. |
| **Local-first & bilingual** | No account, no cloud, no uploads. Spanish and English UI. |

## How it works

1. **Pick media** — a photo, a video or a GIF from the gallery.
2. **Frame & trim** — Fit, Fill or Cutout on the 512 × 512 canvas, then drag the filmstrip handles to choose the clip (10 s max).
3. **Add sound (optional)** — the video's own audio track or a file from the phone, trimmed on a waveform (10 s max).
4. **Polish** — text, doodles and background cutout.
5. **Save to a pack** — 3 to 30 stickers, all static or all animated.
6. **Add to WhatsApp** — Onda exposes the pack through Android's sticker-pack contract; WhatsApp shows its preview and the user confirms.

### WhatsApp's rules, handled for you

| Rule | Limit |
| --- | --- |
| Canvas | 512 × 512 px, WebP |
| Static sticker | ≤ 100 KB |
| Animated sticker | ≤ 500 KB, ≤ 10 s, frames ≥ 8 ms |
| Pack | 3–30 stickers, all static or all animated |
| Tray icon | 96 × 96 px PNG, ≤ 50 KB |
| Sound | ≤ 10 s, ≤ 256 KB per sound (Onda targets ≤ 100 KB); Opus in Ogg (`.opus`, recommended) or AAC in MP4 (`.m4a`) |
| Sound playback | Muted by default in WhatsApp — it plays when the sticker is tapped |
| WhatsApp version | Android 2.26.48.10+ for sound stickers |

- A single invalid sound makes WhatsApp reject the **whole pack**, so Onda validates duration, size and container on-device before opening WhatsApp.
- Sounds are encoded as mono Opus at 32 kbps with normalized loudness and gapless timestamps.
- Whenever a sticker or its sound changes, Onda bumps the pack version so WhatsApp picks up the update.
- Older WhatsApp versions still add the pack, just without sounds.

## Built with

| Layer | Choice |
| --- | --- |
| Language | Kotlin |
| UI | Jetpack Compose + Material 3 |
| Preview & playback | AndroidX Media3 |
| Media pipeline | FFmpeg with `libwebp` and `libopus` (custom LGPL build — FFmpegKit was retired in 2025) |
| Storage | Room + app-private files |
| WhatsApp integration | Sticker `ContentProvider` + `ENABLE_STICKER_PACK` intent, with whitelist check |
| Minimum Android | Android 8.0+ (planned) |

There is no server and no backend.

## Roadmap

**Done:** the complete app frontend (screens, navigation, empty states, rules and tests) in `app/`.

**MVP (v0.1)**

- [ ] Project setup: Kotlin + Compose + custom FFmpeg build
- [ ] Photo → static WebP sticker (≤ 100 KB auto-fit)
- [ ] Video & GIF → animated WebP (≤ 500 KB, ≤ 10 s)
- [ ] Dual trim: clip filmstrip + audio waveform
- [ ] Sound from the video track or an audio file, optional, for static and animated stickers
- [ ] Extras: text, doodles, background cutout
- [ ] Pack builder (3–30 stickers, emoji tags, tray icon, versioning)
- [ ] Sticker ContentProvider + Add to WhatsApp flow + on-device validation
- [ ] Spanish & English UI

**Next (v0.2)**

- [ ] Export / import a pack file to swap packs with friends — still fully on-device
- [ ] Voice recording as a sound source
- [ ] Quality presets and batch editing

**Later**

- [ ] iOS app (Swift) following the same pack contract
- [ ] Optional community gallery — not planned for now

**Release**

- [ ] Google Play closed test (12 testers · 14 days)
- [ ] Production launch

## Privacy

Everything stays on your phone. Onda has no accounts and no backend: your photos, clips, sounds and packs never leave the device. A pack is only handed to WhatsApp when you tap **Add to WhatsApp** and confirm inside WhatsApp.

## Team

Built by [@kurtcobain2728](https://github.com/kurtcobain2728) and [@Gerardl14](https://github.com/Gerardl14).

## Disclaimer

Onda is an independent project and is not affiliated with, endorsed by, or sponsored by WhatsApp or Meta Platforms, Inc. "WhatsApp" is a trademark of Meta Platforms, Inc., used here only to describe compatibility. Use only media and audio you have the rights to use.
