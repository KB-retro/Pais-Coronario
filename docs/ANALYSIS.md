# Análisis Binario PC — *Crow Country*

Inspección realizada con `UnityPy` sobre `Crow Country_Data/globalgamemanagers` y assets asociados (Playbook 01).

## 1. Configuración general y gráficos

| Parámetro | Valor en PC | Notas para Android |
|---|---|---|
| **Unity Version** | `2022.3.49f1` | Usar `unityci/editor:ubuntu-2022.3.49f1-android-3` |
| **Scripting Backend (PC)** | Mono | Compilar en Android con **IL2CPP (`arm64-v8a`)** |
| **Render Pipeline** | Built-in (`m_CustomRenderPipeline: 0`) | Sin URP/LWRP; mantener Built-in |
| **RenderingPath** | `1` (`Forward`) en Tier1, Tier2, Tier3 | Sincronizar con `TierSettingsSync.cs` (`BuildTargetGroup.Android = 7`) |
| **Active Color Space** | `0` (**Gamma**) | Mantener Gamma en `PlayerSettings` |
| **useHDR** | `False` (`hdrMode: 1`) | Mantener `useHDR: False` |
| **QualitySettings** | `Ultra`: `pixelLightCount=4`, `shadows=2`, `shadowResolution=2`, `softParticles=False`, `antiAliasing=0`, `vSyncCount=1` | Ajustar `vSyncCount = 0` y `Application.targetFrameRate` en móvil |
| **Escenas** | 63 escenas (`Assets/Scenes/Prefab/...`) | Cargar por nombre (nunca por índice fijo si se añade escena `Boot`) |

## 2. Librerías y SDKs (`Managed/` y `Plugins/x86_64/`)

- **Input:** `Rewired_Core.dll` + `Rewired_Windows.dll` (`Rewired_DirectInput.dll` nativo).
  - Requiere `Platform.Android`, `alwaysUseUnityInput: 1`, `android_supportUnknownGamepads: 1`, detección de gatillos `L2`/`R2` por delta (`|val - prev| > 0.18`) y controles táctiles nativos (Playbooks 03 y 04).
- **Lógica:** `PlayMaker.dll`, `ConditionalExpression.dll`, `DOTween.dll`, `Unity.Timeline.dll`, `Unity.TextMeshPro.dll`.
- **Addressables:** `Unity.Addressables.dll`, `Unity.ResourceManager.dll` (`StreamingAssets/aa/StandaloneWindows64/*.bundle`).
- **SDKs PC a stubbear en Android:**
  - `Facepunch.Steamworks.Win64.dll` (`steam_api64.dll`)
  - `GalaxyCSharp.dll` / `GalaxyCSharpGlue.dll` (`Galaxy64.dll`)
  - `RenderHeads.AVProMovieCapture.Runtime.dll` (`AVProMovieCapture.dll`)

## 3. Shaders custom detectados (11 + estándar)

Shaders propios que requieren reconstrucción DXBC → GLES3 (Playbook 02):
1. `Hidden/Flashback 94/Color Quantize` (`sharedassets1.assets`)
2. `SFB/CC01GrainCRTBrown` (`globalgamemanagers.assets`)
3. `SFB/CC02RedDitherPoster` (`globalgamemanagers.assets`)
4. `SFB/CC03BlurChromatic` (`globalgamemanagers.assets`)
5. `SFB/CC03BlurChromaticAlpha` (`globalgamemanagers.assets`)
6. `SFB/CC04NoiseColourVignette` (`globalgamemanagers.assets`)
7. `SFB/CC04NoiseColourVignetteAlpha` (`globalgamemanagers.assets`)
8. `SFB/UnlitVertColourAlpha` (`sharedassets18.assets`)
9. `SFB/UnlitVertColourOpaque` (`sharedassets5.assets`)
10. `SFBStandard` (`sharedassets4.assets`)
11. `Unlit/UIPixelate` (`globalgamemanagers.assets` + `aa/*.bundle`)

Además, vigilar `Legacy Shaders/Particles/Multiply` (Playbook 02: asegurar `lerp(1, c, c.a)` para evitar cuadrados negros en partículas transparentes).
