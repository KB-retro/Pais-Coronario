<p align="center">
  <img src="launcher/res/drawable-nodpi/fondo_panoramico.jpg" alt="Crow Country — Android Edition" width="100%">
</p>

# País Coronario — Crow Country Android Edition

Port nativo de **Crow Country** para **Android (`arm64-v8a`, IL2CPP, OpenGL ES 3)** pensado para smartphones y consolas portátiles (Snapdragon, MediaTek/Mali y Tensor), con arquitectura **Launcher + OBB desde tu propia copia legal de PC (SAF)**.

> **Aviso de copyright:** Este repositorio **no contiene ningún asset con copyright** del juego original. El usuario aporta su propia copia legal de PC (`Crow Country_Data` o `.zip`) y el lanzador reconstruye el archivo `.obb` localmente en el dispositivo.

## Novedades y características principales

- **Imagen y formato:** soporte automático o forzado para **16:9**, **4:3** y pantallas panorámicas (**20:9**), con interfaz y marcos adaptados tanto a 4:3 como a 16:9.
- **Gráficos y filtros:**
  - Filtro original del juego con controles independientes de **CRT** y **Dithering PSX**.
  - 8 filtros visuales propios: *PSX Retro*, *CRT Trinitron*, *VHS Terror 1990*, *Cine Survival*, *Noir*, *Night Vision*, *Colores Vivos* y *Líneas de escaneo*.
  - Escalado de resolución (`0.5x` a `1.5x`), antialiasing **FXAA**, nitidez **AMD CAS** y **AMD FSR 1.0**.
- **Fluidez y rendimiento:** objetivo de **30, 60 o 120 FPS**, *frame pacing* (Swappy), GC incremental y contador de FPS opcional.
- **Menú rápido en partida:** acceso con el botón **Atrás** (o botón táctil `⚙`) para cambiar gráficos, controles, trucos, idioma, logros y realizar **guardado / carga rápida por ranuras**. Incluye además botón **Continuar** en el lanzador para saltar directo al último guardado.
- **Controles:**
  - Compatible con mandos físicos (disposición automática o manual **Xbox / Nintendo / PlayStation**).
  - Vibración en mando y en el motor interno de consolas portátiles (RG477M, Odin 2, etc.).
  - **Dos modos táctiles:** *Crow Country* dedicado y *mando Xbox completo* con cámara táctil por deslizamiento, además de editor visual para mover, redimensionar y reasignar botones.
- **Lanzador propio:** arte panorámico/4:3 con efectos ambientales sutiles, vídeo de introducción, música de fondo continua (`AudioTrack` PCM 16-bit con respaldo `MediaPlayer` y selector manual de pista `.mp3`/`.ogg`/`.wav`/`.m4a`/`.flac`), selector de **10 idiomas** sincronizado con el juego (Español, Inglés, Francés, Italiano, Alemán, Portugués, Ruso, Japonés, Coreano y Chino), **15 logros** con aviso en pantalla y sección propia, y **copias de seguridad en `.zip`** para exportar e importar partidas.

## Instalación y uso

1. Instala el APK en tu dispositivo Android (Android 7.0+ / `arm64-v8a`).
2. Abre la app y pulsa **Jugar** (o ve a **Opciones → Juego → Seleccionar carpeta / ZIP del juego**).
3. Elige la carpeta `Crow Country` / `Crow Country_Data` o un archivo `.zip` de tu copia legal de PC. El lanzador generará el archivo `.obb` localmente y extraerá la banda sonora del lanzador si está disponible.
4. Durante la partida, pulsa **Atrás** (o el botón táctil de ajustes) para abrir el menú rápido.

## Stack técnico

- **Motor:** Unity `2022.3.49f1` (Mono en PC → `IL2CPP` `arm64-v8a` en Android)
- **Renderizado:** Built-in Forward (`Gamma`, `OpenGL ES 3`, Swappy, Incremental GC)
- **Input:** Rewired + PlayMaker (con puente Android táctil/mando y vibración)
- **Audio del lanzador:** `MediaExtractor` + `MediaCodec` + `AudioTrack` PCM 16-bit (`USAGE_GAME`) con respaldo automático a `MediaPlayer`
- **Android SDK:** `minSdkVersion 24` (Android 7.0) · `targetSdkVersion 34` (Android 14)

## Estructura del repositorio

- `launcher/`: Lanzador Android Java (`es.kbretro.paiscoronario.*`), recursos gráficos 16:9 y 4:3, iconos adaptativos y vídeo de introducción.
- `patches/`: Parches C# de runtime para Android (`AndroidPortBootstrap.cs`, `CrowCountryTouchControls.cs`, `PaisCoronarioPostFX.cs`, `CrowCountryCheats.cs`, `SteamworksAPI.cs`, `PMControllerType.cs`).
- `shaders/`: Shaders GLES3 reconstruidos y filtros post-proceso propios (`FXAA`, `FSR1`, `Filters`).
- `unity-kit/`: Scripts de editor Unity para la compilación Android (`BuildAndroid.cs`, `GradleManifestPostProcessor.cs`, `RewiredAndroidSceneProcessor.cs`, `ShaderStripper.cs`, `TierSettingsSync.cs`).
- `scripts/`: Herramientas de parcheo y generación de APK genérico (`apply_patches.py`, `make_generic.py`, `fix_rewired_dll.cs`, `inspect_pc.py`).
- `UnityProject/`: Proyecto base Unity (`ProjectSettings`, `AndroidManifest.xml`, escena `Boot` y espejos sincronizados).
- `.github/workflows/build.yml`: Pipeline CI en GitHub Actions (compilación ARM64 IL2CPP + molde OBB + firma APK).
- `docs/ANALYSIS.md`: Diagnóstico binario PC (`UnityPy`) y hoja de ruta técnica.

## Créditos y agradecimientos

- **Juego original:** *Crow Country* por **SFB Games** (Adam Vian & Tom Vian) · Música original de **Ockeroid**.
- **Port Android:** **@Cerebrosolido** (`KB-retro`).
- **Agradecimientos especiales:** a **@Juanmote** por su manuscrito técnico de porteo de Unity a Android, base fundamental para el análisis, shaders GLES3, Rewired, molde OBB y pipeline de compilación.
