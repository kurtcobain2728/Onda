# Onda — Handoff de backend para Gerardo

**Proyecto:** Onda — stickers con sonido para WhatsApp
**Repo:** https://github.com/kurtcobain2728/Onda · **Rama:** `main`
**Fecha:** 25/12/2026 · **Equipo:** @kurtcobain2728 y @Gerardl14

## 1. Resumen

Onda es una app Android nativa (Kotlin + Jetpack Compose) para crear packs de stickers para WhatsApp **con sonido opcional**. El **frontend completo ya está hecho** (pantallas, navegación, estados vacíos, reglas de WhatsApp y tests) y está **sin datos mock**: arranca vacío, listo para conectar el backend.

Lo que falta es exactamente lo de este documento: conectar la galería real del teléfono, la vista previa real, el motor de medios (FFmpeg → WebP/Opus), la persistencia y el puente con WhatsApp.

## 2. Qué ya está hecho (frontend)

- Kotlin + Jetpack Compose (Material 3) · Compose BOM 2026.12.00 · AGP 9.5.3 · Gradle 9.6 · compileSdk/targetSdk 37.1 · minSdk 26 · applicationId `com.onda.stickers`.
- Pantallas y flujos: **Home** (packs + estado vacío + FAB), **Nuevo pack** (nombre + Estático/Animado), **Detalle de pack** (resumen, grid de stickers, visor/eliminar, renombrar, estado Borrador/En WhatsApp), **Selector de medio** (tabs Videos/GIFs, estados vacíos), **Editor 1/2** (encuadre Ajustar/Llenar/Quitar fondo, filmstrip con manijas arrastrables, Texto, Dibujar), **Editor 2/2** (fuente de audio, waveform con manijas, switch de sonido opcional, formato), **confirmación "Vista previa en WhatsApp"** (demo local), **Acerca de**.
- Reglas de WhatsApp puras en `domain/` (límites, validaciones de packs, sanitización de recortes, formato de tiempo) con **12 tests unitarios en verde**.
- Bilingüe **ES / EN** por recursos (`values/` español, `values-en/` inglés). Sin permisos; sin internet.
- Branding: ícono de launcher, fuentes Fredoka + Inter, paleta.

Ya funciona de verdad en la app: crear packs, renombrar, borrar, validar mínimo 3 / máximo 30, "En WhatsApp" con confirmación simulada.

## 3. Mapa del código (dónde tocar)

| Archivo | Contenido |
| --- | --- |
| `app/src/main/java/com/onda/stickers/domain/OndaDomain.kt` | Modelos (`StickerPack`, `Sticker`, `StickerDraft`, `MediaItem`), `WaRules` y funciones puras (`sanitizeTrim`, `formatSeconds`, `newDraft`, validaciones de pack). |
| `.../state/OndaState.kt` | Estado en memoria + navegación + todas las acciones (`createPack`, `pickMedia`, `updateDraft`, `goToSoundStep`, `saveDraft`, `confirmAddToWhatsApp`…). |
| `.../ui/screens/MediaPickerScreen.kt` | Estado vacío de la galería. Hook marcado con `// BACKEND:`. |
| `.../ui/screens/EditorScreen.kt` | Editores 1/2 y 2/2. Preview, filmstrip y waveform (recibe `amplitudes`). |
| `.../ui/screens/HomeScreen.kt`, `PackDetailScreen.kt` | Home y detalle de pack. |
| `.../ui/OndaSheets.kt`, `OndaApp.kt` | Sheets, diálogos, ruteo y toasts. |
| `.../ui/components/OndaComponents.kt` | Design system (botones, tarjetas, trimmers, waveform, placeholders). |
| `app/src/test/.../OndaDomainTest.kt` | 12 tests de reglas puras. |

Los puntos marcados `// BACKEND:` en el código son los enganches.

## 4. Contrato con el frontend

- **`MediaItem(id, kind, label)`** — lo que entrega la galería. Puedes añadir campos (uri, duración, thumbnail…) o mapear a otro modelo y adaptar `pickMedia(packId, media)`.
- **`OndaState.pickMedia(packId, media)`** — hoy crea el `StickerDraft` con `newDraft()` y abre el editor. El backend debe llamarlo cuando el usuario toque un medio real.
- **`WaveformTrimmer(amplitudes = List<Float>)`** — amplitudes 0..1 reales del audio; vacío = línea plana.
- **`Sticker` / `StickerPack`** — hoy sin campo de archivo: añadir `artPath` (u otro) cuando exista el WebP; `StickerTile` y `PackPlaceholder` pasan a mostrar la imagen real.
- **`OndaState.saveDraft(withSound)`** — hoy crea el `Sticker` en memoria; aquí va el encoding real + guardado y luego refrescar el pack.
- **`confirmAddToWhatsApp(packId)`** — hoy solo marca `inWhatsApp = true`; reemplazar por el Intent real a WhatsApp.
- **Persistencia** — `OndaState` vive en memoria y arranca vacío: pasar a Room + archivos privados.

## 5. Reglas de WhatsApp (para el encoder)

- Lienzo **512 × 512 px**, formato **WebP**.
- **Estático:** ≤ 100 KB. **Animado:** ≤ 500 KB, ≤ 10 s, frame ≥ 8 ms; al terminar el loop WhatsApp reposa en el primer frame → el primer frame debe ser la imagen completa.
- **Pack:** 3–30 stickers, todos estáticos **o** todos animados. **Tray icon:** 96 × 96 PNG ≤ 50 KB. Emojis (hasta 3) y `accessibility_text`.
- **Sonido (opcional, uno por sticker):** ≤ 10 s y ≤ 256 KB (recomendado ≤ 100 KB, mono, loudness normalizado). Formatos: **Opus** en Ogg `.opus` (recomendado; sin huecos de timestamp) o **AAC** en MP4 `.m4a` (sin edit list → `-use_editlist 0`). Nombres ≤ 128 caracteres, sin `/` ni `..`.
- Receta oficial de ejemplo: `ffmpeg -ac 1 -af "loudnorm,aresample=48000:async=1:first_pts=0" -c:a libopus -b:a 32k -map_metadata -1 mi_sound.opus`.
- Versión mínima para sonido: **WhatsApp Android 2.26.48.10+**; versiones viejas agregan el pack sin sonido; **un sonido inválido hace que WhatsApp rechace el pack completo**. WhatsApp Business: sin confirmar. `image_data_version` debe subir cuando cambie un sticker o su sonido. El sonido suena **al tocar**.
- Encoding sugerido: **FFmpeg** con build LGPL propio (libwebp / libwebp_anim + libopus); FFmpegKit está retirado desde 2025. Alternativa: MediaCodec + libwebp por JNI (decisión de Gerardo).

## 6. El PACK de Gerardo (en orden; con esto la app cobra vida)

1. **Galería real** (MediaStore / Photo Picker): fotos para packs estáticos; videos y GIFs para animados, con miniatura, nombre y duración. Al tocar → `state.pickMedia(pack.id, mediaItem)`. *Listo cuando:* ves tus medios reales en el picker y entras al editor con su nombre y tipo.
2. **Vista previa real en el editor**: frame real de foto/video/GIF en el canvas, filmstrip con frames reales, waveform real (`amplitudes`) y reproducción del preview. *Listo cuando:* el editor muestra el contenido real y la waveform refleja el audio.
3. **Motor de exportación (FFmpeg)**: video/GIF → WebP animado; foto → WebP estático; auto-ajuste (calidad/fps/escala) hasta entrar en los límites; audio → Opus/M4A con recorte, mono y loudness; validación final (duración, tamaño, contenedor). Devolver archivos y tamaños reales a la UI. *Listo cuando:* `saveDraft` genera archivos válidos dentro de límites.
4. **Persistencia y metadata del pack**: Room + carpeta privada, tray icon 96 × 96 PNG (≤ 50 KB), emojis, `accessibility_text`, `image_data_version`; sobrevivir reinicios. *Listo cuando:* cierras y abres la app y tus packs siguen ahí.
5. **Puente WhatsApp**: `StickerContentProvider` (metadata, stickers, stickers_asset, columna `sticker_sound_file_name`), intent `com.whatsapp.intent.action.ENABLE_STICKER_PACK`, whitelist check, chequeo de versión ≥ 2.26.48.10 y reemplazo del diálogo demo. *Listo cuando:* agregas un pack de 3+ stickers a WhatsApp de verdad y suenan al tocarlos.

**Fase 2 (cuando 1–5 anden):** grabar voz, export/import de pack para amigos, "quitar fondo" real con ML, actualización de versión del pack al editar.

## 7. Lo que Gerardo NO hace (es de @kurtcobain2728)

- Diseño, UX, textos ES/EN y pantallas nuevas.
- Marca/ícono/nombre final, ficha de Play, capturas, política de privacidad, Data Safety, testers (12 por 14 días) y publicación.
- Contenido de ejemplo, emojis, textos de accesibilidad, QA en celulares con WhatsApp real, changelog, README y portfolio.
- Licencias/legal del build FFmpeg (cumplimiento LGPL, avisos) y términos de contenido.
- iOS (app Swift aparte, mismo contrato de packs).

## 8. Cómo correr

```powershell
.\gradlew.bat :app:assembleDebug        # APK -> app/build/outputs/apk/debug/app-debug.apk
.\gradlew.bat :app:testDebugUnitTest    # 12 tests
```

JDK 17, Android SDK 37.1, emulador `Medium_Phone_API_37.0` o celular. App portrait; idioma según el sistema (ES por defecto, EN si el teléfono está en inglés).

## 9. Prompt listo para pegar a tu IA

> Adjunto el handoff de backend de **Onda** (Android, Kotlin + Jetpack Compose; repo https://github.com/kurtcobain2728/Onda). Implementa el **PACK de Gerardo** en el orden del punto 6, respetando el contrato del punto 3 y las reglas del punto 4 y 5. No cambies el diseño, los textos ni la navegación; los estados vacíos se reemplazan por datos reales. Empieza por la **galería real** (paso 1), luego la vista previa (paso 2), el motor FFmpeg (paso 3), la persistencia (paso 4) y el puente WhatsApp (paso 5). Antes de elegir arquitectura de medios (FFmpeg propio vs MediaCodec), pregúntame. Mantén la app compilando y los 12 tests en verde; añade tests para la lógica nueva.
