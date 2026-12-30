#!/usr/bin/env python3
"""Idempotent patcher for AssetRipper-exported Crow Country Unity project (Android arm64-v8a)."""
import os
import shutil
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))


def copy_if_changed(src, dst):
    os.makedirs(os.path.dirname(dst), exist_ok=True)
    with open(src, "rb") as f:
        data = f.read()
    if os.path.exists(dst):
        with open(dst, "rb") as f:
            if f.read() == data:
                return False
    with open(dst, "wb") as f:
        f.write(data)
    return True


def guard_set_resolution(path):
    if not os.path.exists(path):
        return
    with open(path, "r", encoding="utf-8") as f:
        text = f.read()
    if "PAIS_CORONARIO_ANDROID_GUARD" in text:
        return
    lines = text.splitlines(keepends=True)
    out = ["// PAIS_CORONARIO_ANDROID_GUARD\n"]
    for line in lines:
        if "Screen.SetResolution(" in line:
            indent = line[:len(line) - len(line.lstrip())]
            out.append(f"#if !UNITY_ANDROID\n{line}#endif\n")
        else:
            out.append(line)
    with open(path, "w", encoding="utf-8") as f:
        f.writelines(out)


def main():
    if len(sys.argv) < 2:
        print(f"Usage: {sys.argv[0]} <ExportedProject_dir>")
        sys.exit(1)

    proj = os.path.abspath(sys.argv[1])
    assets = os.path.join(proj, "Assets")

    # 1. Steamworks Android stubs
    copy_if_changed(
        os.path.join(REPO_ROOT, "patches", "SteamworksAPI.cs"),
        os.path.join(assets, "Scripts", "Assembly-CSharp", "com", "sfbgames", "general", "apis", "SteamworksAPI.cs"),
    )
    copy_if_changed(
        os.path.join(REPO_ROOT, "patches", "PMControllerType.cs"),
        os.path.join(assets, "Scripts", "Assembly-CSharp", "com", "sfbgames", "playmaker", "PMControllerType.cs"),
    )

    # 2. Android runtime bootstrap + touch controls + postFX + cheats
    android_dir = os.path.join(assets, "Scripts", "AndroidPort")
    for fname in ("AndroidPortBootstrap.cs", "CrowCountryTouchControls.cs", "PaisCoronarioPostFX.cs", "CrowCountryCheats.cs"):
        copy_if_changed(os.path.join(REPO_ROOT, "patches", fname), os.path.join(android_dir, fname))
    bootloader_src = os.path.join(REPO_ROOT, "UnityProject", "Assets", "Scripts", "AndroidPort", "BootLoader.cs")
    if os.path.isfile(bootloader_src):
        copy_if_changed(bootloader_src, os.path.join(android_dir, "BootLoader.cs"))

    # 3. Editor build & post-processor scripts
    editor_dir = os.path.join(assets, "Editor")
    for fname in ("TierSettingsSync.cs", "GradleManifestPostProcessor.cs", "BuildAndroid.cs", "ShaderStripper.cs", "RewiredAndroidSceneProcessor.cs"):
        src = os.path.join(REPO_ROOT, "unity-kit", fname)
        if os.path.exists(src):
            copy_if_changed(src, os.path.join(editor_dir, fname))

    # 3b. Launcher Java sources & drawable assets (OBB + SAF, Ferrari-Chic style)
    launcher_src = os.path.join(REPO_ROOT, "launcher", "java", "es", "kbretro", "paiscoronario")
    launcher_dst = os.path.join(assets, "Plugins", "Android", "java", "es", "kbretro", "paiscoronario")
    if os.path.isdir(launcher_src):
        for fname in os.listdir(launcher_src):
            if fname.endswith(".java"):
                copy_if_changed(os.path.join(launcher_src, fname), os.path.join(launcher_dst, fname))

    res_src = os.path.join(REPO_ROOT, "launcher", "res", "drawable-nodpi")
    obsolete_res = os.path.join(assets, "Plugins", "Android", "res")
    if os.path.exists(obsolete_res):
        shutil.rmtree(obsolete_res)
    obsolete_res_meta = obsolete_res + ".meta"
    if os.path.isfile(obsolete_res_meta):
        os.remove(obsolete_res_meta)
    res_dst = os.path.join(proj, "LauncherRes", "drawable-nodpi")
    if os.path.isdir(res_src):
        for fname in os.listdir(res_src):
            if fname.endswith((".png", ".jpg", ".jpeg")):
                copy_if_changed(os.path.join(res_src, fname), os.path.join(res_dst, fname))

    raw_src = os.path.join(REPO_ROOT, "launcher", "res", "raw")
    raw_dst = os.path.join(proj, "LauncherRes", "raw")
    if os.path.isdir(raw_src):
        for fname in os.listdir(raw_src):
            if fname.lower().endswith(".mp4"):
                copy_if_changed(os.path.join(raw_src, fname), os.path.join(raw_dst, fname))

    manifest_src = os.path.join(REPO_ROOT, "UnityProject", "Assets", "Plugins", "Android", "AndroidManifest.xml")
    manifest_dst = os.path.join(assets, "Plugins", "Android", "AndroidManifest.xml")
    if os.path.isfile(manifest_src) and os.path.abspath(manifest_src) != os.path.abspath(manifest_dst):
        copy_if_changed(manifest_src, manifest_dst)

    icon_src = os.path.join(REPO_ROOT, "launcher", "icon")
    icon_dst = os.path.join(assets, "AppIcon")
    if os.path.isdir(icon_src):
        for fname in os.listdir(icon_src):
            if fname.endswith(".png"):
                copy_if_changed(os.path.join(icon_src, fname), os.path.join(icon_dst, fname))

    # 4. Reconstructed GLES3 shaders (preserve .meta GUIDs)
    shaders_src = os.path.join(REPO_ROOT, "shaders")
    shaders_dst = os.path.join(assets, "Shader")
    for fname in os.listdir(shaders_src):
        if fname.endswith(".shader"):
            copy_if_changed(os.path.join(shaders_src, fname), os.path.join(shaders_dst, fname))

    # 4b. Replace AssetRipper DummyShaderTextExporter TMP shaders in Assets/Resources/shaders/
    # (87 of 101 TMP SDF materials reference these GUIDs directly)
    res_shaders_dst = os.path.join(assets, "Resources", "shaders")
    if os.path.isdir(res_shaders_dst):
        for dst_name, src_name in (
            ("tmp_sdf.shader", "TextMeshPro_Distance Field.shader"),
            ("tmp_sdf-mobile.shader", "TextMeshPro_Mobile_Distance Field.shader"),
            ("tmp_sprite.shader", "TextMeshPro_Sprite.shader"),
        ):
            src_path = os.path.join(shaders_src, src_name)
            dst_path = os.path.join(res_shaders_dst, dst_name)
            if os.path.isfile(src_path) and os.path.isfile(dst_path):
                copy_if_changed(src_path, dst_path)

    # 4c. Preserve Rewired_Core from IL2CPP managed stripping (needed for reflection bridge)
    link_xml_path = os.path.join(assets, "link.xml")
    link_xml_content = (
        '<linker>\n'
        '  <assembly fullname="Rewired_Core" preserve="all"/>\n'
        '</linker>\n'
    )
    os.makedirs(os.path.dirname(link_xml_path), exist_ok=True)
    if not os.path.isfile(link_xml_path) or open(link_xml_path, "r", encoding="utf-8").read() != link_xml_content:
        with open(link_xml_path, "w", encoding="utf-8") as f:
            f.write(link_xml_content)

    # 5. Guard Screen.SetResolution on Android
    guard_set_resolution(os.path.join(assets, "Scripts", "Assembly-CSharp", "com", "sfbgames", "general", "resolution", "ResolutionManager.cs"))
    guard_set_resolution(os.path.join(assets, "Scripts", "Assembly-CSharp", "com", "sfbgames", "playmaker", "PMFullscreen.cs"))
    guard_set_resolution(os.path.join(assets, "Scripts", "Assembly-CSharp", "HutongGames", "PlayMaker", "Actions", "SetScreenResolution.cs"))

    # 5b. Patch CrowCountryCamEffect.cs for native 16:9 / 4:3 aspect ratio + launcher graphics prefs
    cam_fx_path = os.path.join(assets, "Scripts", "Assembly-CSharp", "com", "sfbgames", "crowcountry", "CrowCountryCamEffect.cs")
    if os.path.exists(cam_fx_path):
        with open(cam_fx_path, "r", encoding="utf-8") as f:
            fx = f.read()
        changed_fx = False
        if "RebuildRenderTexturesForAspect" not in fx:
            fx = fx.replace(
                "camRenderTexture1 = new RenderTexture(1248, 702, 0, RenderTextureFormat.ARGB32, RenderTextureReadWrite.sRGB);",
                "RebuildRenderTexturesForAspect((float)Screen.width / Mathf.Max(1, Screen.height));",
            )
            for old_line in (
                "camRenderTexture2 = new RenderTexture(624, 351, 0, RenderTextureFormat.ARGB32, RenderTextureReadWrite.sRGB);",
                "texA550x400 = new RenderTexture(550, 400, 0, RenderTextureFormat.ARGB32);",
                "texA550x400.filterMode = FilterMode.Point;",
                "texB1248x702 = new RenderTexture(1248, 702, 0, RenderTextureFormat.ARGB32, RenderTextureReadWrite.sRGB);",
                "texC1248x702 = new RenderTexture(1248, 702, 0);",
                "texD416x234 = new RenderTexture(416, 234, 0);",
                "texD416x234.filterMode = FilterMode.Point;",
            ):
                fx = fx.replace(old_line, "// [PaisCoronario] moved to RebuildRenderTexturesForAspect")
            helper = """
\t\tprivate float _lastAspect = -1f;

\t\tpublic void RebuildRenderTexturesForAspect(float aspect)
\t\t{
\t\t\tif (aspect <= 0.1f) aspect = 16f / 9f;
\t\t\tif (Mathf.Abs(aspect - _lastAspect) < 0.01f && camRenderTexture1 != null) return;
\t\t\t_lastAspect = aspect;
\t\t\tif (camRenderTexture1 != null) camRenderTexture1.Release();
\t\t\tif (camRenderTexture2 != null) camRenderTexture2.Release();
\t\t\tif (texA550x400 != null) texA550x400.Release();
\t\t\tif (texB1248x702 != null) texB1248x702.Release();
\t\t\tif (texC1248x702 != null) texC1248x702.Release();
\t\t\tif (texD416x234 != null) texD416x234.Release();
\t\t\tint w1 = Mathf.Max(16, Mathf.RoundToInt(702f * aspect));
\t\t\tint w2 = Mathf.Max(8, Mathf.RoundToInt(351f * aspect));
\t\t\tint wA = Mathf.Max(16, Mathf.RoundToInt(400f * aspect));
\t\t\tint wD = Mathf.Max(8, Mathf.RoundToInt(234f * aspect));
\t\t\tcamRenderTexture1 = new RenderTexture(w1, 702, 24, RenderTextureFormat.ARGB32, RenderTextureReadWrite.sRGB);
\t\t\tcamRenderTexture1.wrapMode = TextureWrapMode.Clamp;
\t\t\tcamRenderTexture2 = new RenderTexture(w2, 351, 24, RenderTextureFormat.ARGB32, RenderTextureReadWrite.sRGB);
\t\t\tcamRenderTexture2.wrapMode = TextureWrapMode.Clamp;
\t\t\ttexA550x400 = new RenderTexture(wA, 400, 0, RenderTextureFormat.ARGB32);
\t\t\ttexA550x400.filterMode = FilterMode.Point;
\t\t\ttexA550x400.wrapMode = TextureWrapMode.Clamp;
\t\t\ttexB1248x702 = new RenderTexture(w1, 702, 0, RenderTextureFormat.ARGB32, RenderTextureReadWrite.sRGB);
\t\t\ttexB1248x702.wrapMode = TextureWrapMode.Clamp;
\t\t\ttexC1248x702 = new RenderTexture(w1, 702, 0);
\t\t\ttexC1248x702.wrapMode = TextureWrapMode.Clamp;
\t\t\ttexD416x234 = new RenderTexture(wD, 234, 0);
\t\t\ttexD416x234.filterMode = FilterMode.Point;
\t\t\ttexD416x234.wrapMode = TextureWrapMode.Clamp;
\t\t\tif (crtPostProMaterial != null) crtPostProMaterial.SetTexture("_BlurTex", texC1248x702);
\t\t\tif (crtPostProAlphaMaterial != null) crtPostProAlphaMaterial.SetTexture("_BlurTex", texC1248x702);
\t\t\tif (camera != null) camera.aspect = aspect;
\t\t}
"""
            fx = fx.replace("private void OnPreCull()", helper + "\n\t\tprivate void OnPreCull()")
            changed_fx = True

        if "PAIS_CORONARIO_CAM_RECT_AND_FPS" not in fx:
            fx = "// PAIS_CORONARIO_CAM_RECT_AND_FPS\n" + fx
            fx = fx.replace(
                "QualitySettings.vSyncCount = 1;\n\t\t\tApplication.targetFrameRate = -1;",
                "#if !UNITY_ANDROID\n\t\t\tQualitySettings.vSyncCount = 1;\n\t\t\tApplication.targetFrameRate = -1;\n#endif",
            )
            # Also handle tab/space indentation variants from AssetRipper/ilspy
            if "QualitySettings.vSyncCount = 1;" in fx and "#if !UNITY_ANDROID" not in fx:
                import re as _re_fx
                fx = _re_fx.sub(
                    r"([ \t]*QualitySettings\.vSyncCount\s*=\s*1;\r?\n[ \t]*Application\.targetFrameRate\s*=\s*-1;)",
                    r"#if !UNITY_ANDROID\n\1\n#endif",
                    fx,
                    count=1,
                )
            if "_savedCamRect" not in fx:
                fx = fx.replace(
                    "private void OnPreCull()",
                    "private Rect _savedCamRect = new Rect(0f, 0f, 1f, 1f);\n\n\t\tprivate void OnPreCull()",
                    1,
                )
                import re as _re_fx2
                fx = _re_fx2.sub(
                    r"(private void OnPreCull\(\)\s*\{)",
                    r"\1\n\t\t\tif (camera != null && (camTargetSize == CamTargetSize.S1248x702 || camTargetSize == CamTargetSize.S624x351))\n\t\t\t{\n\t\t\t\t_savedCamRect = camera.rect;\n\t\t\t\tcamera.rect = new Rect(0f, 0f, 1f, 1f);\n\t\t\t}",
                    fx,
                    count=1,
                )
                fx = _re_fx2.sub(
                    r"(camera\.targetTexture\s*=\s*null;)",
                    r"\1\n\t\t\tif (camera != null)\n\t\t\t{\n\t\t\t\tcamera.rect = _savedCamRect;\n\t\t\t}",
                    fx,
                    count=1,
                )
            changed_fx = True

        if "PAIS_CORONARIO_SAFE_NEAR_CLIP" not in fx:
            import re as _re_fx_near
            fx_new = _re_fx_near.sub(
                r"(private void OnPreCull\(\)\s*\{)",
                (
                    r"\1\n"
                    "\t\t\t// PAIS_CORONARIO_SAFE_NEAR_CLIP\n"
                    "\t\t\tif (camera != null && !camera.orthographic && camera.transform.parent != null && Mathf.Abs(camera.transform.localPosition.z) > 30f)\n"
                    "\t\t\t{\n"
                    "\t\t\t\tfloat safeNear = Mathf.Min(150f, Mathf.Abs(camera.transform.localPosition.z) * 0.4f);\n"
                    "\t\t\t\tif (camera.nearClipPlane < safeNear) camera.nearClipPlane = safeNear;\n"
                    "\t\t\t}"
                ),
                fx,
                count=1,
            )
            if fx_new != fx:
                fx = fx_new
                changed_fx = True

        if "PAIS_CORONARIO_NATIVE_FILTER_TOGGLE" not in fx:
            marker = 'Shader.SetGlobalFloat("_newSwitch", isNewSwitch ? 1f : 0f);'
            if marker in fx:
                inject = (
                    marker
                    + "\n#if UNITY_ANDROID && !UNITY_EDITOR\n"
                    + '\t\tbool pcCrt = PaisCoronario.AndroidPort.AndroidPortBootstrap.ReadLauncherBool("PC_CrtFilter", true);\n'
                    + '\t\tbool pcPsx = PaisCoronario.AndroidPort.AndroidPortBootstrap.ReadLauncherBool("PC_PsxDither", true);\n'
                    + '\t\tbool pcNative = PaisCoronario.AndroidPort.AndroidPortBootstrap.ReadLauncherBool("PC_NativeFilter", true);\n'
                    + "\t\tenableSFBFilter = pcCrt;\n"
                    + "\t\tenableCRTBlurFilter = pcCrt;\n"
                    + "\t\tenableCRTPostFilter = pcCrt;\n"
                    + "\t\tenablePSXFilter = pcPsx;\n"
                    + "\t\tif (!pcNative)\n"
                    + "\t\t{\n"
                    + "\t\t\tif (camera != null) camera.targetTexture = null;\n"
                    + "\t\t\tenabled = false;\n"
                    + "\t\t}\n"
                    + "#endif"
                )
                fx = "// PAIS_CORONARIO_NATIVE_FILTER_TOGGLE\n" + fx.replace(marker, inject, 1)
                changed_fx = True

        if changed_fx:
            with open(cam_fx_path, "w", encoding="utf-8") as f:
                f.write(fx)

    # 5b2. Move CharacterCameraPrefab.prefab (+ .meta) into Assets/Resources/ so it is included in Android builds,
    #      and patch MaraLoader.cs to load it from Resources instead of Addressables (with null-safe AudioMixerGroup).
    cc_prefab_src = os.path.join(assets, "CharacterCameraPrefab.prefab")
    cc_prefab_dst_dir = os.path.join(assets, "Resources")
    cc_prefab_dst = os.path.join(cc_prefab_dst_dir, "CharacterCameraPrefab.prefab")
    if os.path.isfile(cc_prefab_src) and not os.path.isfile(cc_prefab_dst):
        os.makedirs(cc_prefab_dst_dir, exist_ok=True)
        shutil.move(cc_prefab_src, cc_prefab_dst)
        if os.path.isfile(cc_prefab_src + ".meta"):
            shutil.move(cc_prefab_src + ".meta", cc_prefab_dst + ".meta")
        print("Moved CharacterCameraPrefab.prefab (+ .meta) to Assets/Resources/.")

    mara_loader_path = os.path.join(assets, "Scripts", "Assembly-CSharp", "Code", "com", "sfbgames", "crowcountry", "MaraLoader.cs")
    if os.path.exists(mara_loader_path):
        with open(mara_loader_path, "r", encoding="utf-8") as f:
            ml = f.read()
        if "PAIS_CORONARIO_MARA_RESOURCES" not in ml:
            mara_patched = """// PAIS_CORONARIO_MARA_RESOURCES
using UnityEngine;
using UnityEngine.Audio;
using com.sfbgames.general.promises;
using com.sfbgames.general.utils;

namespace Code.com.sfbgames.crowcountry
{
\tpublic class MaraLoader : MonoBehaviour
\t{
\t\tpublic AudioMixer mixer;

\t\tpublic bool loadMara = true;

\t\tpublic bool earlyLoader;

\t\tprivate static bool _keepAlive = true;

\t\tprivate static CharacterAndCamera _maraInstance;

\t\tprivate static ResourceRequest _loadingMaraReq;

\t\tprivate static GameObject _maraPrefab;

\t\tprivate static AudioMixer _mixer;

\t\tpublic void Awake()
\t\t{
\t\t\tif (mixer != null)
\t\t\t{
\t\t\t\t_mixer = mixer;
\t\t\t}
\t\t\tif (earlyLoader)
\t\t\t{
\t\t\t\tStaticCoroutinableObject.WaitForSecondsAsPromise(2f).ThenDo((Object o) =>
\t\t\t\t{
\t\t\t\t\tEarlyLoadMara();
\t\t\t\t});
\t\t\t}
\t\t\telse if (loadMara)
\t\t\t{
\t\t\t\tSwitchPerformance.StartPerformanceMode();
\t\t\t\tif (_maraInstance == null)
\t\t\t\t{
\t\t\t\t\tInstantiateMara();
\t\t\t\t}
\t\t\t\tif (_maraInstance != null)
\t\t\t\t{
\t\t\t\t\t_maraInstance.Activate();
\t\t\t\t}
\t\t\t}
\t\t}

\t\tpublic static void DeactivateMara()
\t\t{
\t\t\tif (_maraInstance != null && _keepAlive)
\t\t\t{
\t\t\t\t_maraInstance.Deactivate();
\t\t\t}
\t\t}

\t\tprivate void OnDestroy()
\t\t{
\t\t\tif (_maraInstance != null)
\t\t\t{
\t\t\t\tif (_keepAlive)
\t\t\t\t{
\t\t\t\t\tSwitchPerformance.StartPerformanceMode();
\t\t\t\t\t_maraInstance.Reset();
\t\t\t\t}
\t\t\t\telse
\t\t\t\t{
\t\t\t\t\t_maraInstance = null;
\t\t\t\t}
\t\t\t}
\t\t}

\t\tpublic static void EarlyLoadMara()
\t\t{
\t\t\tif (_maraInstance == null && _maraPrefab == null && _loadingMaraReq == null)
\t\t\t{
\t\t\t\t_loadingMaraReq = Resources.LoadAsync<GameObject>("CharacterCameraPrefab");
\t\t\t}
\t\t}

\t\tprivate void InstantiateMara()
\t\t{
\t\t\tGameObject original = _maraPrefab;
\t\t\tif (original == null && _loadingMaraReq != null && _loadingMaraReq.isDone)
\t\t\t{
\t\t\t\toriginal = _loadingMaraReq.asset as GameObject;
\t\t\t}
\t\t\tif (original == null)
\t\t\t{
\t\t\t\toriginal = Resources.Load<GameObject>("CharacterCameraPrefab");
\t\t\t}
\t\t\tif (original == null)
\t\t\t{
\t\t\t\tDebug.LogError("[PaisCoronario] Could not load CharacterCameraPrefab from Resources!");
\t\t\t\treturn;
\t\t\t}
\t\t\t_maraPrefab = original;
\t\t\tGameObject gameObject = Object.Instantiate(original, transform.root.parent);
\t\t\tgameObject.SetActive(value: false);
\t\t\tif (_mixer != null)
\t\t\t{
\t\t\t\tAudioSource[] componentsInChildren = gameObject.GetComponentsInChildren<AudioSource>(includeInactive: true);
\t\t\t\tfor (int i = 0; i < componentsInChildren.Length; i++)
\t\t\t\t{
\t\t\t\t\tAudioMixerGroup outputAudioMixerGroup = componentsInChildren[i].outputAudioMixerGroup;
\t\t\t\t\tif (outputAudioMixerGroup != null)
\t\t\t\t\t{
\t\t\t\t\t\tAudioMixerGroup[] matched = _mixer.FindMatchingGroups(outputAudioMixerGroup.name);
\t\t\t\t\t\tif (matched != null && matched.Length > 0)
\t\t\t\t\t\t{
\t\t\t\t\t\t\tcomponentsInChildren[i].outputAudioMixerGroup = matched[0];
\t\t\t\t\t\t}
\t\t\t\t\t}
\t\t\t\t}
\t\t\t}
\t\t\tif (_keepAlive)
\t\t\t{
\t\t\t\tObject.DontDestroyOnLoad(gameObject);
\t\t\t}
\t\t\t_maraInstance = gameObject.GetComponent<CharacterAndCamera>();
\t\t}

\t\tpublic static void SetPosition(Transform startPoint, float rotationCharacter, float rotationCamera)
\t\t{
\t\t\tif (_maraInstance != null)
\t\t\t{
\t\t\t\t_maraInstance.SetPosition(startPoint, rotationCharacter, rotationCamera);
\t\t\t}
\t\t}
\t}
}
"""
            with open(mara_loader_path, "w", encoding="utf-8") as f:
                f.write(mara_patched)
            print("Patched MaraLoader.cs to load CharacterCameraPrefab from Resources.")

    # 5c. Patch CrowCountrySave.cs to use persistentDataPath/Saves on Android
    save_cs_path = os.path.join(assets, "Scripts", "Assembly-CSharp", "com", "sfbgames", "playmaker", "CrowCountrySave.cs")
    if os.path.exists(save_cs_path):
        with open(save_cs_path, "r", encoding="utf-8") as f:
            sv = f.read()
        changed_sv = False
        if "PAIS_CORONARIO_SAVE_PATH" not in sv:
            sv = "// PAIS_CORONARIO_SAVE_PATH\n" + sv
            sv = sv.replace(
                'filePath = "Saves/" + filePath;',
                'filePath = System.IO.Path.Combine(Application.persistentDataPath, "Saves", filePath);',
            )
            sv = sv.replace(
                'Directory.Exists("Saves")',
                'Directory.Exists(System.IO.Path.Combine(Application.persistentDataPath, "Saves"))',
            )
            sv = sv.replace(
                'Directory.CreateDirectory("Saves");',
                'Directory.CreateDirectory(System.IO.Path.Combine(Application.persistentDataPath, "Saves"));',
            )
            sv = sv.replace(
                'File.Open(filePath, FileMode.OpenOrCreate)',
                'File.Open(filePath, FileMode.Create)',
            )
            changed_sv = True
        if "cachedGameplayFilter" not in sv:
            sv = sv.replace(
                "public static int currentSaveCount;",
                "public static int currentSaveCount;\n\n\tpublic static PMGlobalVarFilter cachedGameplayFilter;",
                1,
            )
            changed_sv = True
        if changed_sv:
            with open(save_cs_path, "w", encoding="utf-8") as f:
                f.write(sv)

    # 5c2. Quick Resume & Quick Save/Load hooks (Logos -> PMLoadLatestSlot, cache SaveFilterProgress, sidecar cleanup)
    pm_dir_sfg = os.path.join(assets, "Scripts", "Assembly-CSharp", "com", "sfbgames", "playmaker")

    ps5_intent_path = os.path.join(pm_dir_sfg, "PMPS5Intent.cs")
    if os.path.exists(ps5_intent_path):
        with open(ps5_intent_path, "r", encoding="utf-8") as f:
            pi_txt = f.read()
        if "PAIS_CORONARIO_QUICK_RESUME" not in pi_txt and "Fsm.Event(noIntent);" in pi_txt:
            repl = (
                "#if UNITY_ANDROID && !UNITY_EDITOR\n"
                "\t\t\tif (PaisCoronario.AndroidPort.AndroidPortBootstrap.ConsumeQuickResume())\n"
                "\t\t\t{\n"
                "\t\t\t\tFsm.Event(isIntent);\n"
                "\t\t\t\treturn;\n"
                "\t\t\t}\n"
                "#endif\n"
                "\t\t\tFsm.Event(noIntent);"
            )
            with open(ps5_intent_path, "w", encoding="utf-8") as f:
                f.write("// PAIS_CORONARIO_QUICK_RESUME\n" + pi_txt.replace("Fsm.Event(noIntent);", repl, 1))
            print("Patched PMPS5Intent.cs for Quick Resume.")

    load_latest_path = os.path.join(pm_dir_sfg, "PMLoadLatestSlot.cs")
    if os.path.exists(load_latest_path):
        with open(load_latest_path, "r", encoding="utf-8") as f:
            ll_txt = f.read()
        if "PAIS_CORONARIO_LOAD_LATEST_SLOT4" not in ll_txt:
            ll_new = """// PAIS_CORONARIO_LOAD_LATEST_SLOT4
using HutongGames.PlayMaker;
using UnityEngine;

namespace com.sfbgames.playmaker
{
\tpublic class PMLoadLatestSlot : FsmStateAction
\t{
\t\tpublic FsmString sceneToLoad;

\t\tpublic PMGlobalVarFilter filter;

\t\tpublic FsmEvent loadedData;

\t\tpublic FsmEvent noData;

\t\tpublic override void OnEnter()
\t\t{
\t\t\tif (filter != null)
\t\t\t{
\t\t\t\tCrowCountrySave.cachedGameplayFilter = filter;
\t\t\t}
\t\t\tCrowCountrySaveSlot latest = null;
\t\t\tint chosenSlotId = -1;
\t\t\tfor (int s = 1; s <= 4; s++)
\t\t\t{
\t\t\t\tCrowCountrySaveSlot cand = CrowCountrySave.LoadFromSlot(s);
\t\t\t\tif (cand != null && (latest == null || cand.lastSaveTime > latest.lastSaveTime))
\t\t\t\t{
\t\t\t\t\tlatest = cand;
\t\t\t\t\tchosenSlotId = s;
\t\t\t\t}
\t\t\t}
\t\t\tif (latest != null)
\t\t\t{
\t\t\t\tCrowCountrySave.BytesToGlobals(latest.globalVarsBytes, doSet: true, filter);
\t\t\t\tif (sceneToLoad != null)
\t\t\t\t{
\t\t\t\t\tsceneToLoad.Value = latest.lastSavePointScene;
\t\t\t\t}
\t\t\t\tCrowCountrySave.currentSaveCount = latest.lastSaveNumber;
#if UNITY_ANDROID && !UNITY_EDITOR
\t\t\t\tPaisCoronario.AndroidPort.AndroidPortBootstrap.NotifySlotLoadedFromGame(chosenSlotId, sceneToLoad != null ? sceneToLoad.Value : "");
#endif
\t\t\t\tFsm.Event(loadedData);
\t\t\t}
\t\t\telse
\t\t\t{
\t\t\t\tFsm.Event(noData);
\t\t\t}
\t\t}
\t}
}
"""
            with open(load_latest_path, "w", encoding="utf-8") as f:
                f.write(ll_new)
            print("Patched PMLoadLatestSlot.cs to support Slot 4 and cache filter.")

    save_game_path = os.path.join(pm_dir_sfg, "PMSaveGame.cs")
    if os.path.exists(save_game_path):
        with open(save_game_path, "r", encoding="utf-8") as f:
            sg_txt = f.read()
        if "PAIS_CORONARIO_QUICK_SAVE_HOOK" not in sg_txt and "Fsm.Event(flag ? isSuccess : isFailure);" in sg_txt:
            inject = (
                "if (isGameplay && filter != null) { CrowCountrySave.cachedGameplayFilter = filter; }\n"
                "\t\t\t"
                "if (flag)\n"
                "\t\t\t{\n"
                "\t\t\t\ttry\n"
                "\t\t\t\t{\n"
                "\t\t\t\t\tstring posPath = System.IO.Path.Combine(Application.persistentDataPath, \"Saves\", \"save\" + slotID.Value + \".pos\");\n"
                "\t\t\t\t\tif (System.IO.File.Exists(posPath)) System.IO.File.Delete(posPath);\n"
                "\t\t\t\t}\n"
                "\t\t\t\tcatch (System.Exception) { }\n"
                "#if UNITY_ANDROID && !UNITY_EDITOR\n"
                "\t\t\t\tPaisCoronario.AndroidPort.AndroidPortBootstrap.RefreshSaveSlotsMeta();\n"
                "#endif\n"
                "\t\t\t}\n"
                "\t\t\tFsm.Event(flag ? isSuccess : isFailure);"
            )
            with open(save_game_path, "w", encoding="utf-8") as f:
                f.write("// PAIS_CORONARIO_QUICK_SAVE_HOOK\n" + sg_txt.replace("Fsm.Event(flag ? isSuccess : isFailure);", inject, 1))
            print("Patched PMSaveGame.cs for metadata sync & sidecar cleanup.")

    load_game_path = os.path.join(pm_dir_sfg, "PMLoadGame.cs")
    if os.path.exists(load_game_path):
        with open(load_game_path, "r", encoding="utf-8") as f:
            lg_txt = f.read()
        if "PAIS_CORONARIO_QUICK_LOAD_HOOK" not in lg_txt and "CrowCountrySave.BytesToGlobals(crowCountrySaveSlot.globalVarsBytes, doSet: true, filter);" in lg_txt:
            inject = (
                "if (isGameplay && filter != null) { CrowCountrySave.cachedGameplayFilter = filter; }\n"
                "\t\t\tCrowCountrySave.BytesToGlobals(crowCountrySaveSlot.globalVarsBytes, doSet: true, filter);\n"
                "#if UNITY_ANDROID && !UNITY_EDITOR\n"
                "\t\t\tPaisCoronario.AndroidPort.AndroidPortBootstrap.NotifySlotLoadedFromGame(slotID.Value, crowCountrySaveSlot.lastSavePointScene);\n"
                "#endif"
            )
            with open(load_game_path, "w", encoding="utf-8") as f:
                f.write("// PAIS_CORONARIO_QUICK_LOAD_HOOK\n" + lg_txt.replace("CrowCountrySave.BytesToGlobals(crowCountrySaveSlot.globalVarsBytes, doSet: true, filter);", inject, 1))
            print("Patched PMLoadGame.cs to cache filter & trigger sidecar restore.")

    load_scene_path = os.path.join(assets, "Scripts", "Assembly-CSharp", "HutongGames", "PlayMaker", "Actions", "LoadScene.cs")
    if os.path.exists(load_scene_path):
        with open(load_scene_path, "r", encoding="utf-8") as f:
            ls_txt = f.read()
        if 'text.Split("/")' in ls_txt:
            ls_txt = ls_txt.replace('text.Split("/")', "text.Split('/')")
            with open(load_scene_path, "w", encoding="utf-8") as f:
                f.write(ls_txt)

    # 5d. Replace System.MathF with UnityEngine.Mathf across Assembly-CSharp scripts
    import re
    asm_dir = os.path.join(assets, "Scripts", "Assembly-CSharp")
    if os.path.isdir(asm_dir):
        for root, _, files in os.walk(asm_dir):
            for fname in files:
                if not fname.endswith(".cs"):
                    continue
                ep = os.path.join(root, fname)
                with open(ep, "r", encoding="utf-8") as f:
                    et = f.read()
                if "MathF." in et:
                    et2 = re.sub(r"\bMathF\.", "UnityEngine.Mathf.", et)
                    if et2 != et:
                        with open(ep, "w", encoding="utf-8") as f:
                            f.write(et2)

    ifsm_path = os.path.join(assets, "Scripts", "Assembly-CSharp", "com", "sfbgames", "playmaker", "IFsmStateActionGUI.cs")
    if os.path.exists(ifsm_path):
        with open(ifsm_path, "r", encoding="utf-8") as f:
            itxt = f.read()
        if "void OnGUI()" in itxt and "void OnGUI();" not in itxt:
            itxt = "namespace com.sfbgames.playmaker\n{\n\tpublic interface IFsmStateActionGUI\n\t{\n\t\tvoid OnGUI();\n\t}\n}\n"
            with open(ifsm_path, "w", encoding="utf-8") as f:
                f.write(itxt)

    # 5e. Stub GogGalaxyManager.cs and patch Rewired ExternalTools.cs for Android
    gog_path = os.path.join(assets, "Plugins", "Assembly-CSharp-firstpass", "GogGalaxyManager.cs")
    if os.path.exists(gog_path):
        with open(gog_path, "w", encoding="utf-8") as f:
            f.write(
                "// PAIS_CORONARIO_GOG_STUB\n"
                "using UnityEngine;\n\n"
                "[DisallowMultipleComponent]\n"
                "public class GogGalaxyManager : MonoBehaviour\n"
                "{\n"
                "\tpublic string clientID;\n"
                "\tpublic string clientSecret;\n"
                "\tprivate static GogGalaxyManager singleton;\n"
                "\tpublic static GogGalaxyManager Instance => singleton != null ? singleton : new GameObject(\"GogGalaxyManager\").AddComponent<GogGalaxyManager>();\n"
                "\tpublic static bool IsInitialized() => false;\n"
                "\tprivate void Awake() { if (singleton != null) { Object.Destroy(base.gameObject); return; } singleton = this; Object.DontDestroyOnLoad(base.gameObject); }\n"
                "\tprivate void OnDestroy() { if (singleton == this) singleton = null; }\n"
                "}\n"
            )

    ext_path = os.path.join(assets, "Plugins", "Assembly-CSharp-firstpass", "Rewired", "Utils", "ExternalTools.cs")
    if os.path.exists(ext_path):
        with open(ext_path, "r", encoding="utf-8") as f:
            ex = f.read()
        if "PAIS_CORONARIO_REWIRED_ANDROID" not in ex:
            ex = "// PAIS_CORONARIO_REWIRED_ANDROID\n" + ex
            ex = ex.replace("using Rewired.Utils.Platforms.Windows;\n", "")
            ex = ex.replace("using UnityEngine.Windows;\n", "")
            ex = ex.replace("return Main.GetPlatformInitializer();", "return null;")
            ex = ex.replace(
                "UnityEngine.Windows.Input.ForwardRawInput(rawInputHeaderIndices, rawInputDataIndices, indicesCount, rawInputData, rawInputDataSize);",
                "// Android: no Windows raw input",
            )
            with open(ext_path, "w", encoding="utf-8") as f:
                f.write(ex)

    # 5f. Pre-configure TextureImporter Android settings (RGBA32 Uncompressed) before Unity imports
    android_tex_block = (
        "  - serializedVersion: 3\n"
        "    buildTarget: Android\n"
        "    maxTextureSize: 8192\n"
        "    resizeAlgorithm: 0\n"
        "    textureFormat: 4\n"
        "    textureCompression: 0\n"
        "    compressionQuality: 50\n"
        "    crunchedCompression: 0\n"
        "    allowsAlphaSplitting: 0\n"
        "    overridden: 1\n"
        "    ignorePlatformSupport: 0\n"
        "    androidETC2FallbackOverride: 0\n"
        "    forceMaximumCompressionQuality_BC6H_BC7: 0\n"
    )
    tex_patched = 0
    for root, _, files in os.walk(assets):
        if os.sep + "AppIcon" in root:
            continue
        for fname in files:
            if not fname.endswith(".meta"):
                continue
            mp = os.path.join(root, fname)
            with open(mp, "r", encoding="utf-8", errors="ignore") as f:
                mt = f.read()
            if "TextureImporter:" not in mt or "buildTarget: Android" in mt:
                continue
            if "  platformSettings:\n" in mt:
                mt = mt.replace("  nPOTScale: 1\n", "  nPOTScale: 0\n")
                mt = mt.replace("  nPOTScale: 2\n", "  nPOTScale: 0\n")
                mt = mt.replace("  platformSettings:\n", "  platformSettings:\n" + android_tex_block, 1)
                with open(mp, "w", encoding="utf-8") as f:
                    f.write(mt)
                tex_patched += 1
    if tex_patched:
        print(f"Pre-configured {tex_patched} Texture2D .meta files for Android RGBA32 Uncompressed.")

    # 6. Remove Windows-only native/managed plugins if present
    for rel in (
        "Plugins/x86_64",
        "Plugins/Facepunch.Steamworks.Win64.dll",
        "Plugins/GalaxyCSharp.dll",
        "Plugins/Rewired_Windows.dll",
        "Plugins/RenderHeads.AVProMovieCapture.Runtime.dll",
        "Plugins/RenderHeads.AVProMovieCapture.Demos.dll",
    ):
        p = os.path.join(assets, rel)
        if os.path.isdir(p):
            shutil.rmtree(p)
        elif os.path.isfile(p):
            os.remove(p)

    # 7. Null out direct .unity scene GUID references in Assets/MonoBehaviour/*.asset
    # (prevents AssetImportWorker ReadObjectThreaded loop and 20GB+ OOM)
    import glob as _glob
    scene_guids = set()
    for m in _glob.glob(os.path.join(assets, "Scenes", "**", "*.unity.meta"), recursive=True):
        with open(m, "r", encoding="utf-8", errors="ignore") as f:
            gm = re.search(r"guid:\s*([0-9a-f]{32})", f.read())
        if gm:
            scene_guids.add(gm.group(1))
    if scene_guids:
        ref_pat = re.compile(r"\{fileID:\s*-?\d+,\s*guid:\s*([0-9a-f]{32}),\s*type:\s*\d+\}")
        fixed_mb = 0
        for a in _glob.glob(os.path.join(assets, "MonoBehaviour", "*.asset")):
            with open(a, "r", encoding="utf-8", errors="ignore") as f:
                atxt = f.read()
            new_atxt = ref_pat.sub(lambda m: "{fileID: 0}" if m.group(1) in scene_guids else m.group(0), atxt)
            if new_atxt != atxt:
                with open(a, "w", encoding="utf-8") as f:
                    f.write(new_atxt)
                fixed_mb += 1
        if fixed_mb:
            print(f"Cleared direct .unity scene GUID refs in {fixed_mb} MonoBehaviour assets.")

    # 8. Enable built-in Lightmap and Exp/Exp2 Fog shader stripping in GraphicsSettings.asset
    gs_path = os.path.join(proj, "ProjectSettings", "GraphicsSettings.asset")
    if os.path.isfile(gs_path):
        with open(gs_path, "r", encoding="utf-8", errors="ignore") as f:
            gs = f.read()
        for k, v in (
            ("m_LightmapStripping", "1"),
            ("m_FogStripping", "1"),
            ("m_LightmapKeepPlain", "0"),
            ("m_LightmapKeepDirCombined", "0"),
            ("m_LightmapKeepDynamicPlain", "0"),
            ("m_LightmapKeepDynamicDirCombined", "0"),
            ("m_LightmapKeepShadowMask", "0"),
            ("m_LightmapKeepSubtractive", "0"),
            ("m_FogKeepLinear", "1"),
            ("m_FogKeepExp", "0"),
            ("m_FogKeepExp2", "0"),
        ):
            gs = re.sub(rf"(\b{k}:\s*)\d+", rf"\g<1>{v}", gs)
        with open(gs_path, "w", encoding="utf-8") as f:
            f.write(gs)

    # 9. Enable Rewired UnityInputSource & unknown Android gamepads in scenes/prefabs (Playbook 03)
    rewired_patched = 0
    for ext in ("*.unity", "*.prefab"):
        for yp in _glob.glob(os.path.join(assets, "**", ext), recursive=True):
            with open(yp, "r", encoding="utf-8", errors="ignore") as f:
                ytxt = f.read()
            if "alwaysUseUnityInput:" not in ytxt and "android_supportUnknownGamepads:" not in ytxt:
                continue
            new_ytxt = ytxt
            for k, v in (
                ("alwaysUseUnityInput", "1"),
                ("android_supportUnknownGamepads", "1"),
                ("useXInput", "0"),
                ("useDirectInput", "0"),
                ("useRawInput", "0"),
                ("useSteamControllerSupport", "0"),
            ):
                new_ytxt = re.sub(rf"(\b{k}:\s*)\d+", rf"\g<1>{v}", new_ytxt)
            if new_ytxt != ytxt:
                with open(yp, "w", encoding="utf-8") as f:
                    f.write(new_ytxt)
                rewired_patched += 1
    if rewired_patched:
        print(f"Configured Rewired Android UnityInputSource in {rewired_patched} scenes/prefabs.")

    # 10. Patch Rewired InputManager platform detection, joystick count actions,
    #     KeyboardOrControllerCheck, and all 12 PlayMaker input actions for direct AndroidInputBridge.
    rewired_im_path = os.path.join(assets, "Plugins", "Assembly-CSharp-firstpass", "Rewired", "InputManager.cs")
    if os.path.isfile(rewired_im_path):
        with open(rewired_im_path, "r", encoding="utf-8") as f:
            im_txt = f.read()
        if "PAIS_CORONARIO_REWIRED_PLATFORM" not in im_txt:
            new_im = "// PAIS_CORONARIO_REWIRED_PLATFORM\n" + im_txt.replace(
                "platform = Platform.Windows;",
                "#if UNITY_ANDROID\n\t\t\tplatform = Platform.Android;\n\t\t\tscriptingBackend = ScriptingBackend.IL2CPP;\n#else\n\t\t\tplatform = Platform.Windows;\n#endif",
                1,
            )
            if new_im != "// PAIS_CORONARIO_REWIRED_PLATFORM\n" + im_txt:
                with open(rewired_im_path, "w", encoding="utf-8") as f:
                    f.write(new_im)
                print("Patched Rewired/InputManager.cs for Platform.Android.")

    rw_joy_cnt_path = os.path.join(
        assets, "Plugins", "Assembly-CSharp-firstpass", "Rewired", "Integration", "PlayMaker", "RewiredGetJoystickCount.cs"
    )
    if os.path.isfile(rw_joy_cnt_path):
        with open(rw_joy_cnt_path, "r", encoding="utf-8") as f:
            jc_txt = f.read()
        if "PAIS_CORONARIO_JOYSTICK_COUNT" not in jc_txt:
            target = "UpdateStoreValue(ReInput.controllers.joystickCount);"
            repl = (
                "#if UNITY_ANDROID\n"
                "\t\t\tUpdateStoreValue(UnityEngine.Mathf.Max(1, ReInput.isReady ? ReInput.controllers.joystickCount : 0));\n"
                "#else\n"
                "\t\t\tUpdateStoreValue(ReInput.controllers.joystickCount);\n"
                "#endif"
            )
            if target in jc_txt:
                with open(rw_joy_cnt_path, "w", encoding="utf-8") as f:
                    f.write("// PAIS_CORONARIO_JOYSTICK_COUNT\n" + jc_txt.replace(target, repl, 1))
                print("Patched RewiredGetJoystickCount.cs for Android.")

    koc_path = os.path.join(assets, "Scripts", "Assembly-CSharp", "com", "sfbgames", "playmaker", "KeyboardOrControllerCheck.cs")
    if os.path.isfile(koc_path):
        with open(koc_path, "r", encoding="utf-8") as f:
            koc_txt = f.read()
        if "PAIS_CORONARIO_ANDROID_CONTROLLER" not in koc_txt:
            new_koc = koc_txt
            new_koc = new_koc.replace(
                "public static bool isKeyboard = true;",
                "#if UNITY_ANDROID\n\t\tpublic static bool isKeyboard = false;\n#else\n\t\tpublic static bool isKeyboard = true;\n#endif",
                1,
            )
            new_koc = re.sub(
                r"(if\s*\(\s*ReInput\.players\.GetPlayer\(0\)\.GetAnyButtonDown\(\)\s*\|\|\s*ReInput\.players\.GetPlayer\(0\)\.GetAnyNegativeButtonDown\(\)\s*\))",
                r"if (PaisCoronario.AndroidPort.AndroidInputBridge.AnyButtonDown || (ReInput.isReady && (ReInput.players.GetPlayer(0).GetAnyButtonDown() || ReInput.players.GetPlayer(0).GetAnyNegativeButtonDown())))",
                new_koc,
                count=1,
            )
            new_koc = re.sub(
                r"(else\s+if\s*\(\s*Input\.anyKeyDown\s*&&\s*CrowCountryKeyMap\.currentMap\.GetAnyKeyDown\(\)\s*\)\s*\{\s*isKeyboard\s*=\s*true;\s*\})",
                r"#if !UNITY_ANDROID\n\t\t\t\1\n#endif",
                new_koc,
                count=1,
            )
            if new_koc != koc_txt:
                with open(koc_path, "w", encoding="utf-8") as f:
                    f.write("// PAIS_CORONARIO_ANDROID_CONTROLLER\n" + new_koc)
                print("Patched KeyboardOrControllerCheck.cs for Android.")

    pm_actions_dir = os.path.join(assets, "Scripts", "Assembly-CSharp", "HutongGames", "PlayMaker", "Actions")
    input_bridge_files = (
        "GetButton.cs",
        "GetButtonDown.cs",
        "GetButtonUp.cs",
        "GetAxis.cs",
        "GetAxisVector.cs",
        "AxisEvent.cs",
        "AxisEventExtended.cs",
        "AxisEndedEvent.cs",
        "AxisRawEvent.cs",
        "PolarDirectionEvent.cs",
        "InputLook.cs",
        "RigidbodyTranslatePositionAuto.cs",
        "GetConnectedJoystickNumber.cs",
    )
    bridge_subs = (
        (
            re.compile(r"ReInput\.players\.GetPlayer\(0\)\.GetButton\(([^()]+)\)"),
            r"PaisCoronario.AndroidPort.AndroidInputBridge.GetButton(\1, ReInput.isReady && ReInput.players.GetPlayer(0).GetButton(\1))",
        ),
        (
            re.compile(r"ReInput\.players\.GetPlayer\(0\)\.GetButtonDown\(([^()]+)\)"),
            r"PaisCoronario.AndroidPort.AndroidInputBridge.GetButtonDown(\1, ReInput.isReady && ReInput.players.GetPlayer(0).GetButtonDown(\1))",
        ),
        (
            re.compile(r"ReInput\.players\.GetPlayer\(0\)\.GetButtonUp\(([^()]+)\)"),
            r"PaisCoronario.AndroidPort.AndroidInputBridge.GetButtonUp(\1, ReInput.isReady && ReInput.players.GetPlayer(0).GetButtonUp(\1))",
        ),
        (
            re.compile(r"ReInput\.players\.GetPlayer\(0\)\.GetAxis\(([^()]+)\)"),
            r"PaisCoronario.AndroidPort.AndroidInputBridge.GetAxis(\1, ReInput.isReady ? ReInput.players.GetPlayer(0).GetAxis(\1) : 0f)",
        ),
        (
            re.compile(r"ReInput\.players\.GetPlayer\(0\)\.GetAxisRaw\(([^()]+)\)"),
            r"PaisCoronario.AndroidPort.AndroidInputBridge.GetAxisRaw(\1, ReInput.isReady ? ReInput.players.GetPlayer(0).GetAxisRaw(\1) : 0f)",
        ),
    )
    patched_actions = 0
    for fname in input_bridge_files:
        fpath = os.path.join(pm_actions_dir, fname)
        if not os.path.isfile(fpath):
            continue
        with open(fpath, "r", encoding="utf-8") as f:
            atxt = f.read()
        if "PAIS_CORONARIO_INPUT_BRIDGE" in atxt:
            continue
        new_atxt = atxt
        if fname == "GetConnectedJoystickNumber.cs":
            new_atxt = new_atxt.replace(
                "ReInput.players.GetPlayer(0).controllers.joystickCount",
                "UnityEngine.Mathf.Max(1, ReInput.isReady ? ReInput.players.GetPlayer(0).controllers.joystickCount : 0)",
            )
        else:
            for pat, repl in bridge_subs:
                new_atxt = pat.sub(repl, new_atxt)
        if new_atxt != atxt:
            with open(fpath, "w", encoding="utf-8") as f:
                f.write("// PAIS_CORONARIO_INPUT_BRIDGE\n" + new_atxt)
            patched_actions += 1
    if patched_actions:
        print(f"Patched {patched_actions} PlayMaker input actions with AndroidInputBridge.")

    # 11. Patch Rewired PlayMaker vibration actions (Assembly-CSharp-firstpass) + DeviceVibrate.cs (Assembly-CSharp)
    #     so both external gamepad motors and internal console motors (e.g. Anbernic RG477M / Odin 2) rumble.
    #     NOTE: Keep RewiredAndroidHaptics self-contained inside Assembly-CSharp-firstpass to avoid cross-assembly refs.
    rw_pm_dir = os.path.join(assets, "Plugins", "Assembly-CSharp-firstpass", "Rewired", "Integration", "PlayMaker")

    rw_set_vib_path = os.path.join(rw_pm_dir, "RewiredJoystickSetVibration.cs")
    if os.path.isfile(rw_set_vib_path):
        with open(rw_set_vib_path, "r", encoding="utf-8") as f:
            sv_txt = f.read()
        if "PAIS_CORONARIO_HAPTICS" not in sv_txt:
            target = (
                "\tprotected override void DoUpdate()\n"
                "\t{\n"
                "\t\tif (HasJoystick && motorIndex.Value >= 0)\n"
                "\t\t{\n"
                "\t\t\tmotorLevel.Value = Mathf.Clamp01(motorLevel.Value);\n"
                "\t\t\tif (Joystick.supportsVibration && motorIndex.Value < Joystick.vibrationMotorCount)\n"
                "\t\t\t{\n"
                "\t\t\t\tJoystick.SetVibration(motorIndex.Value, motorLevel.Value, duration.Value, stopOtherMotors.Value);\n"
                "\t\t\t}\n"
                "\t\t}\n"
                "\t}"
            )
            repl = (
                "\tprotected override void DoUpdate()\n"
                "\t{\n"
                "\t\tif (motorIndex.Value < 0)\n"
                "\t\t{\n"
                "\t\t\treturn;\n"
                "\t\t}\n"
                "\t\tmotorLevel.Value = Mathf.Clamp01(motorLevel.Value);\n"
                "#if UNITY_ANDROID && !UNITY_EDITOR\n"
                "\t\tRewiredAndroidHaptics.SetVibration(motorLevel.Value, duration.Value, motorIndex.Value);\n"
                "#endif\n"
                "\t\tif (HasJoystick && Joystick.supportsVibration && motorIndex.Value < Joystick.vibrationMotorCount)\n"
                "\t\t{\n"
                "\t\t\tJoystick.SetVibration(motorIndex.Value, motorLevel.Value, duration.Value, stopOtherMotors.Value);\n"
                "\t\t}\n"
                "\t}"
            )
            helper = (
                "\n#if UNITY_ANDROID && !UNITY_EDITOR\n"
                "internal static class RewiredAndroidHaptics\n"
                "{\n"
                "\tprivate static UnityEngine.AndroidJavaClass _cls;\n"
                "\tprivate static bool _failed;\n"
                "\tprivate static void Ensure()\n"
                "\t{\n"
                "\t\tif (_cls != null || _failed) return;\n"
                "\t\ttry { _cls = new UnityEngine.AndroidJavaClass(\"es.kbretro.paiscoronario.JuegoActivity\"); }\n"
                "\t\tcatch { _failed = true; }\n"
                "\t}\n"
                "\tpublic static void SetVibration(float level, float durationSec, int motorIndex)\n"
                "\t{\n"
                "\t\tEnsure();\n"
                "\t\tif (_cls == null) return;\n"
                "\t\ttry { _cls.CallStatic(\"vibrar\", level, durationSec, motorIndex); } catch { }\n"
                "\t}\n"
                "\tpublic static void Stop()\n"
                "\t{\n"
                "\t\tEnsure();\n"
                "\t\tif (_cls == null) return;\n"
                "\t\ttry { _cls.CallStatic(\"detenerVibracion\"); } catch { }\n"
                "\t}\n"
                "}\n"
                "#endif\n"
            )
            if target in sv_txt:
                new_sv = "// PAIS_CORONARIO_HAPTICS\n" + sv_txt.replace(target, repl, 1) + helper
                with open(rw_set_vib_path, "w", encoding="utf-8") as f:
                    f.write(new_sv)
                print("Patched RewiredJoystickSetVibration.cs with RewiredAndroidHaptics.")
            else:
                # Fallback regex for braced / whitespace variants
                pat = re.compile(
                    r"protected\s+override\s+void\s+DoUpdate\s*\(\s*\)\s*\{[^}]*?Joystick\.SetVibration\([^;]+;\s*\}\s*\}\s*\}",
                    re.DOTALL,
                )
                if pat.search(sv_txt):
                    new_sv = "// PAIS_CORONARIO_HAPTICS\n" + pat.sub(repl, sv_txt, count=1) + helper
                    with open(rw_set_vib_path, "w", encoding="utf-8") as f:
                        f.write(new_sv)
                    print("Patched RewiredJoystickSetVibration.cs (regex) with RewiredAndroidHaptics.")

    rw_all_vib_path = os.path.join(rw_pm_dir, "RewiredPlayerSetAllControllerVibration.cs")
    if os.path.isfile(rw_all_vib_path):
        with open(rw_all_vib_path, "r", encoding="utf-8") as f:
            av_txt = f.read()
        if "PAIS_CORONARIO_HAPTICS" not in av_txt:
            marker = "motorLevel.Value = Mathf.Clamp01(motorLevel.Value);"
            if marker in av_txt:
                repl = (
                    marker
                    + "\n#if UNITY_ANDROID && !UNITY_EDITOR\n"
                    + "\t\tRewiredAndroidHaptics.SetVibration(motorLevel.Value, duration.Value, motorIndex.Value);\n"
                    + "#endif"
                )
                with open(rw_all_vib_path, "w", encoding="utf-8") as f:
                    f.write("// PAIS_CORONARIO_HAPTICS\n" + av_txt.replace(marker, repl, 1))
                print("Patched RewiredPlayerSetAllControllerVibration.cs.")

    for stop_name in ("RewiredPlayerStopJoystickVibration.cs", "RewiredPlayerStopAllControllerVibration.cs"):
        sp = os.path.join(rw_pm_dir, stop_name)
        if os.path.isfile(sp):
            with open(sp, "r", encoding="utf-8") as f:
                stxt = f.read()
            if "PAIS_CORONARIO_HAPTICS" not in stxt:
                m = re.search(r"protected\s+override\s+void\s+DoUpdate\s*\(\s*\)\s*\{", stxt)
                if m:
                    inject = m.group(0) + "\n#if UNITY_ANDROID && !UNITY_EDITOR\n\t\tRewiredAndroidHaptics.Stop();\n#endif"
                    with open(sp, "w", encoding="utf-8") as f:
                        f.write("// PAIS_CORONARIO_HAPTICS\n" + stxt[:m.start()] + inject + stxt[m.end():])
                    print(f"Patched {stop_name}.")

    rw_sup_path = os.path.join(rw_pm_dir, "RewiredJoystickGetSupportsVibration.cs")
    if os.path.isfile(rw_sup_path):
        with open(rw_sup_path, "r", encoding="utf-8") as f:
            sup_txt = f.read()
        if "PAIS_CORONARIO_HAPTICS" not in sup_txt and "UpdateStoreValue(Joystick.supportsVibration);" in sup_txt:
            repl = (
                "#if UNITY_ANDROID && !UNITY_EDITOR\n"
                "\t\tUpdateStoreValue(true);\n"
                "#else\n"
                "\t\tUpdateStoreValue(Joystick.supportsVibration);\n"
                "#endif"
            )
            with open(rw_sup_path, "w", encoding="utf-8") as f:
                f.write("// PAIS_CORONARIO_HAPTICS\n" + sup_txt.replace("UpdateStoreValue(Joystick.supportsVibration);", repl, 1))
            print("Patched RewiredJoystickGetSupportsVibration.cs.")

    rw_cnt_path = os.path.join(rw_pm_dir, "RewiredJoystickGetVibrationMotorCount.cs")
    if os.path.isfile(rw_cnt_path):
        with open(rw_cnt_path, "r", encoding="utf-8") as f:
            cnt_txt = f.read()
        if "PAIS_CORONARIO_HAPTICS" not in cnt_txt and "UpdateStoreValue(Joystick.vibrationMotorCount);" in cnt_txt:
            repl = (
                "#if UNITY_ANDROID && !UNITY_EDITOR\n"
                "\t\tUpdateStoreValue(UnityEngine.Mathf.Max(2, HasJoystick ? Joystick.vibrationMotorCount : 0));\n"
                "#else\n"
                "\t\tUpdateStoreValue(Joystick.vibrationMotorCount);\n"
                "#endif"
            )
            with open(rw_cnt_path, "w", encoding="utf-8") as f:
                f.write("// PAIS_CORONARIO_HAPTICS\n" + cnt_txt.replace("UpdateStoreValue(Joystick.vibrationMotorCount);", repl, 1))
            print("Patched RewiredJoystickGetVibrationMotorCount.cs.")

    dev_vib_path = os.path.join(pm_actions_dir, "DeviceVibrate.cs")
    if os.path.isfile(dev_vib_path):
        with open(dev_vib_path, "r", encoding="utf-8") as f:
            dv_txt = f.read()
        if "PAIS_CORONARIO_HAPTICS" not in dv_txt and "public override void OnEnter()" in dv_txt:
            repl = (
                "public override void OnEnter()\n"
                "\t{\n"
                "#if UNITY_ANDROID && !UNITY_EDITOR\n"
                "\t\tPaisCoronario.AndroidPort.AndroidHaptics.Vibrate(0.75f, 0.25f, 0);\n"
                "#endif\n"
                "\t\tFinish();\n"
                "\t}"
            )
            new_dv = re.sub(r"public\s+override\s+void\s+OnEnter\s*\(\s*\)\s*\{\s*Finish\s*\(\s*\)\s*;\s*\}", repl, dv_txt, count=1)
            if new_dv != dv_txt:
                with open(dev_vib_path, "w", encoding="utf-8") as f:
                    f.write("// PAIS_CORONARIO_HAPTICS\n" + new_dv)
                print("Patched DeviceVibrate.cs.")

    print("Patches applied idempotently to", proj)


if __name__ == "__main__":
    main()
