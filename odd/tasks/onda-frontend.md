# Onda — frontend-only Android app (static backend)

Feature: `onda-frontend` · Branch: `feature/onda-frontend` · Delivery: work-unit commits on feature branch, no push · Test runner: `./gradlew.bat :app:testDebugUnitTest` + `./gradlew.bat :app:assembleDebug`

## Specs

- **S1** — Android app in Kotlin named **Onda**, Android-only for now, Spanish primary UI and English when the device is set to English: "app móvil sea en kotlin o flutter preferiblemente kotlin", "Multi ídiomas ingles y español también."
- **S2** — Create stickers from photos (static), videos and GIFs (animated) with the WhatsApp limits already researched: 512 × 512 WebP; static ≤ 100 KB; animated ≤ 500 KB and ≤ 10 s; packs of 3–30 stickers, all static or all animated.
- **S3** — Dual trim selectors: "selector de que parte a que parte quiere que sea el sticker en caso de ser videos o gif tanto del audio como del video o gif". Clip range ≤ 10 s and an independent audio range ≤ 10 s.
- **S4** — Optional sound on any sticker (static and animated): "Lo del audio MVP pista del propio video o archivos de audio que se suba de forma Opcional en caso de videos." / "Sonidos en stickers estáticos sip también lo quiero jajaja."
- **S5** — Extras in the sticker editor: "Edición extra si." → text, doodles and background cutout.
- **S6** — Pack flow ends with "Agregar a WhatsApp" (mock confirmation inside the app; real ContentProvider integration is backend, later):
  - Pack with fewer than 3 stickers cannot be added.
  - Pack at 30 stickers cannot take more stickers.
  - Adding, removing, renaming or editing anything sets the pack back to "Borrador" / pending update.
- **S7** — "primero haz la app completa completa de frontend pero con funciones y botones estáticos eso sí yo la probaré y te diré para hacer de backend una que otra cosita para así luego decirle a Gerardo que hará por favor": every screen, dialog, button and navigation path works against in-memory mock data; no real media decoding/encoding, no ContentProvider, no filesystem, no network. Architecture keeps the backend boundary explicit (`domain/` pure Kotlin rules + mock `MediaSample` data), ready to swap for the real backend/FFmpeg work.
- **S8** — Local-first: no accounts, no network permission, no uploads ("Quiero que funcione solo con las cosas locales del usuario").

## Tasks

- T1 · S1,S8 · Scaffold Android project (Gradle 9.6.0, AGP 9.5.3, Compose BOM 2026.12.00), manifest, launcher icon, bundled Fredoka/Inter fonts, ES/EN string resources. Route: inline.
- T2 · S2,S3,S6 · Domain model + pure pack/trim rules + unit tests (RED → GREEN). Route: inline.
- T3 · S5,S6,S7 · Compose state holder (`OndaState`): navigation, seeded mock packs, draft editor state, all actions. Route: inline.
- T4 · S1,S5 · Design system (colors, typography, gradients, checkerboard, sticker tile, badges, buttons, segmented control, meters, waveform). Route: inline.
- T5 · S1,S6 · Home (packs list, tip, FAB) + New pack sheet + Pack detail (summary, sticker grid, sticky CTA, validation hints) + rename / sticker viewer / WhatsApp confirmation / About sheets. Route: inline.
- T6 · S2,S3,S4,S5 · Media picker (photo / video / GIF samples) + Editor step 1/2 (frame modes, extras, filmstrip trim) + Sound step 2/2 (source tabs, waveform trim, on/off toggle, size meter, save/skip). Route: inline.
- T7 · all · Build `assembleDebug`, run unit tests, verify screens (emulator screenshots if available), polish strings/styles, commit work units. Route: inline.
- T8 · S7,S8 · Virgin build for backend handoff: remove every piece of mock data (seed packs, demo gallery, fake KB sizes, fake waveform, emoji artwork). Real empty states on Home, pack detail and media picker; brand placeholder art; WhatsApp limit cards keep only published rules. Route: inline.

## Log

- **L1** (2026-12-25) — User request, verbatim: «Ese loco está espectacular mi pana.

  Ahora empecemos con el desarrollo de la app por favor enfócate más que todo en hacer toda la app completísima pero más que todo frontend mi pana, las funcionalidades del backend se la dejaremos a nuestro amigo Gerardo mi pana más que todo, primero haz la app completa completa de frontend pero con funciones y botones estáticos eso sí yo la probaré y te diré para hacer de backend una que otra cosita para así luego decirle a Gerardo que hará por favor»
- L2 (2026-12-25) — Environment recon: Android SDK at `C:\Users\kurtc\AppData\Local\Android\Sdk` (platforms 34, 36, 37.0, 37.1), build-tools 35/36, JDK 17 on PATH, Android Studio JBR 25, cached Gradle 8.11.1/8.13/9.6.0, AGP 8.13.2/9.5.3, Kotlin Compose plugin 2.5.0, Compose BOM 2026.12.00; proven config from local project `COD Mobile` (AGP 9.5.3 built-in Kotlin, no kotlin-android plugin). AVD available: `Medium_Phone_API_37.0`.
- L3 (2026-12-25) — Decisions: package/applicationId `com.onda.stickers` (changeable before Play app creation); portrait-only mock app; custom state-based navigation (no Navigation library dependency); mock media/sticker artwork = emoji on brand gradients (matches README mockups); backend boundary kept pure (`domain/` Kotlin, no Android imports).
- L4 (2026-12-25) — Verified: `:app:assembleDebug` SUCCESS (debug APK ≈ 20.9 MB) and `:app:testDebugUnitTest` 11/11 green. Ran on AVD `Medium_Phone_API_37.0`: Home (EN locale), Pack detail, Media picker (Videos/GIFs tabs), Clip editor 1/2, Sound editor 2/2, New pack sheet; confirmed add sticker (with and without sound), pack flips to Draft, toast shows, Add-to-WhatsApp CTA enables at ≥3. Fixes found while testing: hero prefix space trimmed by resources (quoted), trimmer time labels clipped at track edges (clamped), dialogs inset above nav bar (`DialogProperties(decorFitsSystemWindows = false)`). Mock boundaries left for backend (Gerardo): emoji gallery, fake KB sizes and waveform, mock WhatsApp confirmation dialog; real FFmpeg encode / gallery / ContentProvider are the next backend work.
- L5 (2026-12-25) — User follow-up: «Ok ahora hazla pero sin los mockup osea hazla bien bien pero sin data falta hazla como se vería realmente para dejarla ya virgen cuando Gerardo empiece a hacer el backend». Removed the seed catalog, `MediaSample`, emoji/gradient artwork, KB meters and waveform bars. `OndaState` now boots with zero packs; Home shows a real empty state + "Crear mi primer pack"; pack detail keeps its empty state; Media picker shows per-tab empty states ("La galería real se conecta cuando el backend esté listo", hook marked for Gerardo); editor preview, filmstrip and waveform use neutral placeholders (waveform accepts real `amplitudes` when provided); WhatsApp rules cards show only published limits, no invented numbers. Tests rewritten (12/12 green), `assembleDebug` OK, verified on AVD: empty Home → New pack sheet → empty pack detail → empty picker.
- L6 (2026-12-25) — Handoff for backend: added `docs/BACKEND-HANDOFF.md` + `docs/onda-handoff-gerardo.pdf` (4 pages, Spanish) describing what exists, code map, frontend contract, WhatsApp rules, Gerardo's backend pack (gallery, real preview, FFmpeg encoding, persistence, WhatsApp bridge), what Gerardo does not do, how to run, and a ready-to-paste AI prompt. Updated status/roadmap lines in README.md and README.en.md. Merged to `main` and pushed (with `feature/onda-frontend`).
