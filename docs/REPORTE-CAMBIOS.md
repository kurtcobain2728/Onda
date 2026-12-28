# Reporte de cambios — Backend de Onda

**Fecha del reporte:** 28 de diciembre de 2026
**Repositorio:** https://github.com/kurtcobain2728/Onda
**Rama:** `main`
**Base anterior:** `81525c8` (handoff de backend)
**Último commit funcional en `main`:** `449230a` (26/12/2026)
**Alcance:** implementación de los 5 pasos del `docs/BACKEND-HANDOFF.md`, correcciones
derivadas de QA en dispositivo, pruebas, evidencia y documentación.

---

## 1. Resumen ejecutivo

Se implementó el backend completo de Onda y se integró en `main` mediante fast-forward desde
`feat/backend` (7 commits, sin merge ni force push). La app ya no usa datos mock en el flujo de
medios: lee la galería real, muestra frames y waveforms reales, exporta stickers WebP y audio
Opus con un build propio de FFmpeg LGPL, persiste los packs en Room + archivos privados y
entrega los packs a WhatsApp mediante el ContentProvider e intent oficiales.

| Indicador | Resultado |
| --- | --- |
| Pasos del handoff completados | 5 / 5 |
| Commits integrados en `main` | 7 (`8f1c477` → `449230a`) |
| Archivos tocados | 57 (+5.243 / −123 líneas; sin contar este reporte) |
| Tests unitarios | 44 en verde |
| APK debug final | 28.639.440 B (~27,3 MB) |
| Binarios FFmpeg | `arm64-v8a` 3.526.960 B · `x86_64` 4.034.536 B |
| QA en dispositivo (BlueStacks 5.22, Android 9 API 28, x86_64) | 8/8 checks + 1/1 persistencia + flujo UI completo |
| Estado de `origin/main` verificado | `449230ac3a097721e783c34cfb7bbb7041511136` |

---

## 2. Cambios por área

### 2.1 Paso 1 — Galería real (MediaStore)

- Nuevo `data/media/MediaGallery.kt`:
  - Consulta fotos, GIFs (`image/gif`) y videos desde `MediaStore.Images` / `MediaStore.Video`.
  - Ordena por `DATE_ADDED DESC`, excluye `IS_PENDING` en Android 10+ y limita a 500 ítems.
  - Amplía `MediaItem` con `uri`, `durationMs`, `mimeType`, `dateAddedSeconds`, `sizeBytes`
    (con valores por defecto para conservar compatibilidad).
  - `MediaMime`, `MediaSizing`, `GalleryPermissions` y formateo de duración.
- Permisos por versión:
  - Android 8–12 (API 26–32): `READ_EXTERNAL_STORAGE` (`maxSdkVersion=32`).
  - Android 13 (API 33): `READ_MEDIA_IMAGES` / `READ_MEDIA_VIDEO`.
  - Android 14+ (API 34+): acceso completo o parcial con `READ_MEDIA_VISUAL_USER_SELECTED`.
- `MediaPickerScreen` reemplaza el estado vacío por un grid real de 3 columnas con miniaturas
  asíncronas, nombre, duración y estados de permiso, carga y vacío.
- Nuevos `MediaImages` (miniaturas/decode muestreado) y `MediaThumbnail`.
- Copia mínima añadida en ES/EN: `picker_loading`, `picker_permission_title`,
  `picker_permission_body`, `picker_permission_button`; `picker_empty_body` actualizado.
- Tests nuevos: `MediaGalleryTest` (7).

### 2.2 Paso 2 — Vista previa real en el editor

- `data/media/MediaFrames.kt`: frames reales de foto/video/GIF (`MediaMetadataRetriever`,
  `Movie`), duración y filmstrip de 6 frames.
- `EditorScreen`:
  - Lienzo con frame real (debounce de 90 ms y cuantización a 100 ms).
  - Filmstrip con frames reales en `FilmstripTrimmer(frames = …)`.
  - Waveform real de 64 buckets (`AudioWaveform` con `MediaExtractor` + `MediaCodec`, soporte
    PCM16/float, normalización RMS con raíz cuadrada).
  - Selector de archivo de audio (`OpenDocument`, permiso persistible, nombre visible).
  - Reproducción real del tramo elegido con `AudioPreviewPlayer` (`MediaPlayer`).
- Dominio: `StickerDraft.audioUri`/`audioLabel`; `Sticker.artPath`/`soundPath`.
- Tests nuevos: `AudioWaveformTest` (5).

### 2.3 Paso 3 — Motor de exportación con FFmpeg propio (opción B)

- Build propio LGPL de **FFmpeg 9.1 + libwebp 1.6.0 + libopus 1.5.2** para `arm64-v8a` y
  `x86_64`, estático, PIE, alineado a 16 KB, con dependencias finales solo `libc.so` y
  `libm.so`.
- Binarios versionados en `app/src/main/jniLibs/<abi>/libffmpeg.so`; script reproducible en
  `scripts/ffmpeg/build-android.sh`.
- `packaging.jniLibs.useLegacyPackaging = true` para que Android extraiga `libffmpeg.so` a
  `nativeLibraryDir` y `ProcessBuilder` pueda ejecutarlo.
- `data/export/ExportPlanner.kt`: límites de WhatsApp, ladders de calidad/fps, argumentos
  FFmpeg, validadores WebP/Opus y duración Ogg (granule − preSkip).
- `data/export/StickerRenderer.kt`: composición 512×512 (Ajustar/Llenar/Quitar fondo como Fit
  con transparencia, doodle y texto con Fredoka).
- `data/export/FfmpegStickerExporter.kt`:
  - **Foto → WebP estático** ≤100 KB; calidades 85 → 1.
  - **Video/GIF → WebP animado** ≤500 KB y ≤10 s; ladder
    `15fps/q75 → 12fps/q55 → 12fps/q40 → 10fps/q25 → 10fps/q15 → 8fps/q10 → 6fps/q5 → 4fps/q3`.
  - **Audio → Opus en Ogg** ≤256 KB y ≤10 s; bitrates 32k → 24k → 16k, con `loudnorm`,
    `aresample=48000`, mono y `map_metadata -1`.
  - Validación de cabeceras, tamaños y duración antes de entregar archivos.
- **Corrección posterior a QA (`e9d29f5`)**: el decodificador AAC de BlueStacks Android 9
  devolvía la mitad de las muestras. Se eliminó `AudioPcm`/MediaCodec del camino de exportación
  y se agregó `AudioSourcePreparer`:
  - Pista de video: remux a `.m4a` con `MediaExtractor` + `MediaMuxer` (sin decodificar).
  - Archivo de audio: copia del documento a caché.
  - FFmpeg decodifica, recorta, normaliza y codifica Opus en una sola pasada.
  - FFmpeg se reconstruyó con demuxers/decoders de audio (`mov`, `mp3`, `wav`, `flac`, `ogg`,
    `aac`, `matroska`, `amr`; decoders `aac`, `mp3`, `mp3float`, `flac`, `opus`, `vorbis`,
    `alac`, variantes PCM; parsers `aac`, `mpegaudio`, `opus`, `flac`, `vorbis`).
- Documentación: `docs/FFMPEG.md`, `THIRD_PARTY_NOTICES.md`.
- Tests nuevos: `ExportPlannerTest` (9).

### 2.4 Paso 4 — Persistencia y metadata

- Room 2.8.5 + KSP 2.3.16:
  - `data/db/OndaEntities.kt`: tablas `packs` y `stickers` (FK cascade, índice por pack).
  - `data/db/OndaDao.kt`, `OndaDatabase.kt`.
  - `data/db/OndaRepository.kt`: `savePack` transaccional, mapeos, `loadPacksBlocking` para
    Binder, limpieza de archivos huérfanos y `deletePack`.
- `OndaApplication.kt` + `AppContainer`: scope de aplicación, base de datos, repositorio y
  exportador.
- Archivos privados en `filesDir/stickers/<packId>/`: `<stId>.webp`, `<stId>_sound.opus`,
  `tray_icon.png`.
- `TrayIconFactory`: PNG 96×96 ≤50 KB con gradiente de marca + arte del primer sticker o glifo
  de Onda.
- Metadata para WhatsApp: emojis por defecto (📷 foto, 🎬 video, ✨ GIF),
  `accessibilityText` acotado (125 estático / 255 animado), `imageDataVersion` que sube al
  agregar/eliminar sticker o renombrar pack, e `inWhatsApp` que se reinicia en esos cambios.
- IDs basados en UUID (`pack-<uuid>` / `st-<uuid>`).
- `OndaState`: carga inicial desde Room, cadena serializada `persist()` +
  `awaitPersistence()`, exportación asíncrona con estado `saving`, bloqueo de `back()` durante
  la exportación.
- UI: `ArtworkImage`; `StickerTile`, `PackPlaceholder`, Home, detalle y visor muestran el arte
  real; spinner de carga inicial.
- Tests nuevos: `PersistenceRulesTest` (4).

### 2.5 Paso 5 — Puente real con WhatsApp

- `whatsapp/StickerContentProvider.kt`:
  - Rutas `metadata`, `metadata/<id>`, `stickers/<id>`, `stickers_asset/<id>/<file>`.
  - Columnas oficiales, incluida `sticker_sound_file_name`.
  - Assets servidos con `AssetFileDescriptor` desde archivos privados, validando nombres y ruta
    canónica (path traversal rechazado).
  - `getType` para WebP, PNG, OGG y M4A.
- `data/whatsapp/WhatsAppBridge.kt`:
  - Detección de WhatsApp consumidor/Business, versión mínima 2.26.48.10 para packs con sonido,
    whitelist oficial y decisión de intent directo/chooser/already-added.
  - Intent `com.whatsapp.intent.action.ENABLE_STICKER_PACK` con extras `sticker_pack_id`,
    `sticker_pack_authority`, `sticker_pack_name`.
- `OndaSheets`: lanza el intent real con `ActivityResultLauncher`; `RESULT_OK` marca
  “En WhatsApp” y persiste; cancelación/error muestra toast y registra `validation_error` en
  logcat (`OndaWhatsApp`).
- Manifest: provider exportado con authority `${applicationId}.stickercontentprovider`,
  `readPermission="com.whatsapp.sticker.READ"`, `<queries>` para `com.whatsapp` y
  `com.whatsapp.w4b`.
- Copy mínimo: toasts de WhatsApp ausente/desactualizado/error y eliminación del sufijo
  “(demostración)/(demo)” en `toast_added_whatsapp`.
- Tests nuevos: `WhatsAppPolicyTest` (7).

### 2.6 QA en dispositivo, correcciones y evidencia

- Harness de QA solo debug: `app/src/debug/java/com/onda/stickers/qa/QaSmokeSuite.kt` y
  `QaRunnerActivity.kt` (no se incluye en release); wrapper fino
  `app/src/androidTest/.../OndaSmokeInstrumentation.kt`.
- Se ejecutó en **BlueStacks 5.22.166.1003 · Android 9 (API 28) · x86_64** con el APK debug:
  - `phase main`: **8/8 PASS**.
  - `phase verify_persist` tras `am force-stop`: **1/1 PASS**.
  - Flujo de UI por adb: crear pack **QAUI**, ver fotos reales en MediaStore, entrar al editor
    con frame real, exportar 3 stickers, abrir el sheet de WhatsApp y ver el toast real
    “WhatsApp no está instalado en este teléfono.”.
- Bugs encontrados y corregidos:
  1. Sonido de pista de video salía en 0,819 s en vez de 1,20 s (decodificador AAC de
     BlueStacks devolvía la mitad de muestras). Corregido con `AudioSourcePreparer` + decodificación
     por FFmpeg; resultado final 1,20 s exactos (video) y 1,00 s (WAV).
  2. El primer frame de un WebP animado en modo Ajustar puede venir recortado a su rectángulo
     visible por `libwebp_anim` (p. ej. 512×384@(0,64) dentro de canvas 512×512); es válido para
     WhatsApp y la validación de QA se ajustó para comprobar canvas 512×512, rect dentro del
     canvas y primer frame completo en modo Llenar opaco.
- Evidencia en `docs/qa/`:
  - `01-home-after-restart.png`
  - `02-editor-real-frame.png`
  - `03-pack-detail-3-stickers.png`
  - `04-whatsapp-missing-toast.png`
  - `05-home-ui-pack-after-restart.png`

### 2.7 Documentación y reportes

- `docs/FFMPEG.md`: build, componentes, pipeline, validación en host/dispositivo, licencias.
- `docs/BACKEND-IMPLEMENTATION.md`: arquitectura, estado, resultados de QA, checklist y
  limitaciones.
- `docs/Onda-Backend-Report.pdf`: informe detallado de 32 páginas con arquitectura, pasos,
  tablas de pruebas, QA y capturas.
- `THIRD_PARTY_NOTICES.md`: versiones y licencias de FFmpeg, libwebp y libopus.
- Este archivo: `docs/REPORTE-CAMBIOS.md`.

### 2.8 Build, configuración y assets

- `build.gradle.kts`: plugin KSP 2.3.16.
- `app/build.gradle.kts`: Room 2.8.5, KSP, `packaging.jniLibs.useLegacyPackaging = true`,
  runner de instrumentación propio.
- `AndroidManifest.xml`: permisos de medios, `<queries>` de WhatsApp, provider,
  `OndaApplication`.
- `app/src/debug/AndroidManifest.xml` + assets debug `smoke.gif` y `smoke_av.mp4`.
- `app/src/main/res/values/strings.xml` y `values-en/strings.xml`: copy mínimo indicado arriba.

---

## 3. Commits integrados en `main`

| Commit | Mensaje | Archivos | Líneas | Contenido |
| --- | --- | ---: | ---: | --- |
| `8f1c477` | feat(gallery): load real photos, videos and GIFs from MediaStore | 10 | +876 / −32 | Paso 1 |
| `ea7a0d1` | feat(editor): show real frames, filmstrip, waveform and audio preview | 8 | +624 / −40 | Paso 2 |
| `0b10ea8` | feat(export): bundle own LGPL FFmpeg build for WebP and Opus stickers | 19 | +1.535 / −23 | Paso 3 |
| `bf8cf42` | feat(backend): persist packs with Room and wire real WhatsApp sticker bridge | 25 | +1.545 / −46 | Pasos 4 y 5 + docs |
| `332277e` | docs: add detailed backend implementation report PDF | 2 | +2 | Primer PDF |
| `e9d29f5` | fix(export): decode source audio with FFmpeg; add on-device QA harness and evidence | 22 | +968 / −289 | Corrección de audio + QA + evidencia |
| `449230a` | docs: update backend report PDF with device QA results | 1 | PDF | PDF actualizado con QA |
| **Total neto** | `81525c8..449230a` | **57** | **+5.243 / −123** | `origin/main` verificado |

---

## 4. Pruebas y verificación

### Tests unitarios (44 en verde)

| Clase | Tests | Cobertura |
| --- | ---: | --- |
| `OndaDomainTest` (existente) | 12 | Reglas de packs, trim, formato, constantes |
| `MediaGalleryTest` | 7 | MIME/tipos, duración, permisos por API, acceso parcial, sample size |
| `AudioWaveformTest` | 5 | Buckets RMS, normalización, estéreo, PCM16/float, silencio, tope 10 s |
| `ExportPlannerTest` | 9 | Límites, ladders, frameCount, args WebP/Opus, validadores, nombres seguros |
| `PersistenceRulesTest` | 4 | Versión/reset de WhatsApp, pack lleno, artworkPath, defaults |
| `WhatsAppPolicyTest` | 7 | Versiones, decisiones de destino, whitelist, contrato de columnas |

### Verificación en dispositivo (BlueStacks Android 9 · x86_64)

- `native_ffmpeg_executable`: PASS (`libffmpeg.so` 4.034.536 B extraído y ejecutable).
- `export_static_photo`: PASS (512×512, 12.602 B).
- `export_animated_gif`: PASS (canvas 512×512, 12 frames, 1.199 ms, 62.210 B).
- `export_animated_video_with_track_sound`: PASS (16 frames, 1.532 ms, 55.418 B; sonido
  1,20 s exactos, 5.864 B).
- `export_wav_sound_with_photo`: PASS (sonido 1,00 s, 5.007 B).
- `gallery_mediastore_and_decoders`: PASS (fotos, GIF, video, thumbnail, frame, filmstrip,
  waveform 64 buckets).
- `room_repository_tray_and_persistence`: PASS (versión 5, 3 stickers, tray 10.204 B).
- `whatsapp_content_provider`: PASS (metadata, stickers, assets, mime, path traversal
  rechazado).
- `persist_after_restart`: PASS tras `am force-stop`.
- Flujo UI completo por adb y persistencia del pack creado por UI (`QAUI`): OK.

### Comandos de verificación

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug --console=plain
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n com.onda.stickers/.qa.QaRunnerActivity --es phase main
adb shell am force-stop com.onda.stickers
adb shell am start -n com.onda.stickers/.qa.QaRunnerActivity --es phase verify_persist
adb logcat -d -s OndaSmoke:I OndaSmoke:E
```

---

## 5. Estado de `main` y colaboración

- `origin/main` = `449230ac3a097721e783c34cfb7bbb7041511136` (verificado con `git ls-remote` y
  con la API de GitHub).
- `main` local apunta al mismo commit; no hay commits pendientes de subir.
- La cuenta **`Gerardl14`** es colaboradora del repositorio: permisos `push=true`,
  `triage=true`, `pull=true`, `admin=false`; el endpoint de colaboradores responde `204`.
- Colaboradores actuales: `kurtcobain2728` (dueño) y `Gerardl14`.

---

## 6. Pendientes y próximos pasos

1. **WhatsApp real en teléfono físico:** agregar un pack desde Onda y confirmar dentro de
   WhatsApp que el pack se agrega y el sonido suena al tocar (requiere WhatsApp ≥ 2.26.48.10
   registrado; en BlueStacks no hay WhatsApp instalado).
2. **Binario `arm64-v8a` en dispositivo ARM físico:** la QA en dispositivo se ejecutó con el
   binario x86_64; el arm64 se compiló con el mismo script y configuración.
3. **Permisos Android 13/14:** validar diálogos de `READ_MEDIA_*` y acceso parcial
   (`READ_MEDIA_VISUAL_USER_SELECTED`) en un teléfono actualizado.
4. Si WhatsApp rechaza un pack, leer `adb logcat -s OndaWhatsApp` para el `validation_error`.
5. Fase 2 del handoff: “quitar fondo” real con ML, grabación de voz, edición de stickers
   guardados, borrado de pack en UI, export/import entre amigos, iOS y publicación.

---

## 7. Referencias

- Handoff original: `docs/BACKEND-HANDOFF.md`
- Implementación y QA: `docs/BACKEND-IMPLEMENTATION.md`
- FFmpeg propio: `docs/FFMPEG.md` y `scripts/ffmpeg/build-android.sh`
- Informe detallado en PDF: `docs/Onda-Backend-Report.pdf`
- Evidencia de QA: `docs/qa/`
- Contrato oficial de referencia: `github.com/WhatsApp/stickers` (rama `main`)
