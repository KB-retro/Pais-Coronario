# País Coronario — Port Android de *Crow Country*

Port técnico de **Crow Country** (Unity `2022.3.49f1` PC) a **Android (`arm64-v8a`, IL2CPP, OpenGL ES 3)** siguiendo la arquitectura **Launcher sin copyright (OBB + SAF)**.

> Este repositorio **no contiene ningún asset con copyright** del juego original. El usuario aporta su propia copia legal de PC y el launcher genera/carga los datos localmente en el dispositivo.

## Stack técnico detectado (PC)

- **Motor:** Unity `2022.3.49f1` (Mono en PC → IL2CPP `arm64-v8a` en Android)
- **Render Pipeline:** Built-in (`Forward`, Color Space `Gamma`, `useHDR: False`)
- **Input:** Rewired + PlayMaker
- **Assets:** 63 escenas + Addressables (`StreamingAssets/aa/`)
- **Audio:** Unity Audio estándar (sin FMOD)
- **SDKs PC a sustituir por stubs:** `Facepunch.Steamworks.Win64`, `GalaxyCSharp`, `AVProMovieCapture`

## Estructura

- `docs/ANALYSIS.md`: Diagnóstico binario PC (`UnityPy`) y hoja de ruta técnica.
- `unity-kit/`: Scripts C# reutilizables para el proyecto Unity (`TierSettingsSync.cs`, `GradleManifestPostProcessor.cs`).
- `scripts/`: Herramientas de inspección binaria PC vs APK (`inspect_pc.py`).
