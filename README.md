<p align="center">
  <a href="README.en.md">English</a> · <b>Español</b>
</p>

<p align="center">
  <img src="assets/es/onda-banner.png" alt="Onda — tus stickers, con sonido" width="100%">
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Plataforma-Android-3DDC84?logo=android&logoColor=white&style=flat-square" alt="Plataforma: Android">
  <img src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white&style=flat-square" alt="Kotlin + Jetpack Compose">
  <img src="https://img.shields.io/badge/Estado-Dise%C3%B1o%20%C2%B7%20maquetas-FF8A1E?style=flat-square" alt="Estado: diseño y maquetas">
  <img src="https://img.shields.io/badge/Precio-Gratis-0B7F6F?style=flat-square" alt="Gratis">
</p>

<h1 align="center">Onda</h1>

<p align="center"><b>Convierte fotos, videos y GIFs en packs de stickers para WhatsApp, con sonido.</b></p>

> **Estado del proyecto:** frontend Android en marcha. La app (Kotlin + Jetpack Compose) ya vive en `app/`: pantallas, estados vacíos, reglas de WhatsApp y tests; el backend de medios (galería, encoding, puente con WhatsApp) es el siguiente paso.

## ¿Qué es Onda?

Onda es una app Android gratuita, escrita en Kotlin, que convierte el contenido que ya está en tu teléfono en **packs de stickers para WhatsApp, con sonido opcional**.

Elige una foto, un video o un GIF, decide exactamente qué tramo se convierte en sticker y, si quieres, agrégale un sonido recortado al momento exacto. Cuando alguien toca el sticker en WhatsApp, suena.

WhatsApp abrió *Sticker Sounds* (sonido en stickers) a los packs de terceros en diciembre de 2026. Onda está construida alrededor de eso: todo corre en el dispositivo, no hay cuenta y nada se sube. La interfaz viene en español e inglés.

## Pantallas

<table>
  <tr>
    <td align="center" width="25%"><img src="assets/es/screen-packs.png" alt="Pantalla de inicio de Onda con los packs de stickers" width="200"><br><b>Packs</b><br><sub>Cada pack vive en tu teléfono</sub></td>
    <td align="center" width="25%"><img src="assets/es/screen-clip.png" alt="Selector de tramo para un sticker de video o GIF" width="200"><br><b>Selector de tramo</b><br><sub>Elige el tramo exacto de un video o GIF</sub></td>
    <td align="center" width="25%"><img src="assets/es/screen-sound.png" alt="Recorte de sonido con waveform" width="200"><br><b>Recorte de sonido</b><br><sub>Elige el sonido que suena al tocar</sub></td>
    <td align="center" width="25%"><img src="assets/es/screen-pack.png" alt="Constructor de packs con el botón Agregar a WhatsApp" width="200"><br><b>Pack y envío</b><br><sub>De 3 a 30 stickers y «Agregar a WhatsApp»</sub></td>
  </tr>
</table>

<sub>Maquetas de la interfaz planeada (en español). La app está pensada en español e inglés desde el día uno.</sub>

## Qué hace

| Función | Detalles |
| --- | --- |
| **Fotos → stickers** | Cualquier imagen se convierte en un sticker WebP estático de 512 × 512 (≤ 100 KB), con encuadre Ajustar, Llenar o Quitar fondo. |
| **Videos y GIFs → stickers animados** | Recorta el tramo (≤ 10 s) y conviértelo en un WebP animado (≤ 500 KB). |
| **Dos rangos independientes** | Un filmstrip elige el tramo del video o GIF; un waveform aparte elige el tramo del audio. No tienen que coincidir. |
| **Sonido en cualquier sticker** | Opcional en stickers estáticos y animados por igual: la pista de audio del propio video o cualquier archivo de audio del teléfono. |
| **Extras** | Texto, dibujos y quitar fondo directamente en el editor del sticker. |
| **Constructor de packs** | De 3 a 30 stickers por pack, todos estáticos o todos animados; emojis, ícono de bandeja automático y versionado del pack. |
| **Agregar a WhatsApp en un toque** | Onda valida todos los límites de WhatsApp antes de abrir la pantalla de confirmación de la propia app. |
| **Auto-ajuste** | La calidad y los fps se ajustan solos hasta que cada sticker entra en el límite de tamaño. |
| **Local y bilingüe** | Sin cuenta, sin nube, sin subidas. Interfaz en español e inglés. |

## Cómo funciona

1. **Elige el contenido** — una foto, un video o un GIF de la galería.
2. **Encuadra y recorta** — Ajustar, Llenar o Quitar fondo sobre el lienzo de 512 × 512; después arrastra las manijas del filmstrip para elegir el tramo (máx. 10 s).
3. **Agrega sonido (opcional)** — la pista del propio video o un archivo del teléfono, recortado sobre un waveform (máx. 10 s).
4. **Pule** — texto, dibujos y quitar fondo.
5. **Guarda en un pack** — de 3 a 30 stickers, todos estáticos o todos animados.
6. **Agrega a WhatsApp** — Onda expone el pack mediante el contrato de sticker packs de Android; WhatsApp muestra la vista previa y el usuario confirma.

### Las reglas de WhatsApp, ya resueltas

| Regla | Límite |
| --- | --- |
| Lienzo | 512 × 512 px, WebP |
| Sticker estático | ≤ 100 KB |
| Sticker animado | ≤ 500 KB, ≤ 10 s, frames ≥ 8 ms |
| Pack | 3–30 stickers, todos estáticos o todos animados |
| Ícono de bandeja | PNG de 96 × 96 px, ≤ 50 KB |
| Sonido | ≤ 10 s y ≤ 256 KB por sonido (Onda apunta a ≤ 100 KB); Opus en Ogg (`.opus`, recomendado) o AAC en MP4 (`.m4a`) |
| Reproducción | Silenciado por defecto en WhatsApp; suena cuando se toca el sticker |
| Versión de WhatsApp | Android 2.26.48.10+ para sonido |

- Un solo sonido inválido hace que WhatsApp rechace el **pack completo**; por eso Onda valida duración, tamaño y contenedor en el dispositivo antes de abrir WhatsApp.
- Los sonidos se codifican en Opus mono a 32 kbps, con sonoridad normalizada y marcas de tiempo sin huecos.
- Cada vez que cambia un sticker o su sonido, Onda sube la versión del pack para que WhatsApp tome la actualización.
- Las versiones viejas de WhatsApp agregan el pack igual, pero sin sonido.

## Tecnologías

| Capa | Elección |
| --- | --- |
| Lenguaje | Kotlin |
| UI | Jetpack Compose + Material 3 |
| Vista previa y reproducción | AndroidX Media3 |
| Pipeline de medios | FFmpeg con `libwebp` y `libopus` (compilación LGPL propia — FFmpegKit fue retirado en 2025) |
| Almacenamiento | Room + archivos privados de la app |
| Integración con WhatsApp | `ContentProvider` de stickers + intent `ENABLE_STICKER_PACK`, con verificación de whitelist |
| Android mínimo | Android 8.0+ (planeado) |

No hay servidor ni backend.

## Hoja de ruta

**Hecho:** el frontend completo de la app (pantallas, navegación, estados vacíos, reglas y tests) en `app/`.

**MVP (v0.1)**

- [ ] Setup del proyecto: Kotlin + Compose + build propio de FFmpeg
- [ ] Foto → sticker WebP estático (auto-ajuste ≤ 100 KB)
- [ ] Video y GIF → WebP animado (≤ 500 KB, ≤ 10 s)
- [ ] Doble recorte: filmstrip del clip + waveform del audio
- [ ] Sonido desde la pista del video o un archivo, opcional, para estáticos y animados
- [ ] Extras: texto, dibujos y quitar fondo
- [ ] Constructor de packs (3–30 stickers, emojis, ícono de bandeja, versionado)
- [ ] ContentProvider de stickers + flujo Agregar a WhatsApp + validación en el dispositivo
- [ ] Interfaz en español e inglés

**Siguiente (v0.2)**

- [ ] Exportar / importar un pack como archivo para compartirlo con amigos — todo sigue en el dispositivo
- [ ] Grabación de voz como fuente de sonido
- [ ] Presets de calidad y edición por lotes

**Más adelante**

- [ ] App iOS (Swift) siguiendo el mismo contrato de packs
- [ ] Galería comunitaria opcional — por ahora no está planeada

**Lanzamiento**

- [ ] Prueba cerrada en Google Play (12 testers · 14 días)
- [ ] Lanzamiento a producción

## Privacidad

Todo se queda en tu teléfono. Onda no tiene cuentas ni backend: tus fotos, clips, sonidos y packs nunca salen del dispositivo. Un pack solo se entrega a WhatsApp cuando tocas **Agregar a WhatsApp** y confirmas dentro de WhatsApp.

## Equipo

Hecho por [@kurtcobain2728](https://github.com/kurtcobain2728) y [@Gerardl14](https://github.com/Gerardl14).

## Aviso legal

Onda es un proyecto independiente y no está afiliado, respaldado ni patrocinado por WhatsApp ni por Meta Platforms, Inc. «WhatsApp» es una marca de Meta Platforms, Inc. y se menciona aquí solo para describir compatibilidad. Usa únicamente contenido y audio sobre los que tengas derechos.
