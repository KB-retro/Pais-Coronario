using System;
using System.IO;
using System.Linq;
using UnityEditor;
using UnityEditor.Android;
using UnityEditor.Build.Reporting;
using UnityEngine;
using UnityEngine.Rendering;

public static class BuildAndroid
{
    public static void Build()
    {
        EditorUserBuildSettings.SwitchActiveBuildTarget(BuildTargetGroup.Android, BuildTarget.Android);

        int buildNum = 1;
        string[] codeCandidates =
        {
            GetArg("-androidVersionCode"),
            Environment.GetEnvironmentVariable("ANDROID_VERSION_CODE"),
            Environment.GetEnvironmentVariable("GITHUB_RUN_NUMBER")
        };
        foreach (string candidate in codeCandidates)
        {
            if (!string.IsNullOrEmpty(candidate) && int.TryParse(candidate, out int parsed) && parsed > 0)
            {
                buildNum = parsed;
                break;
            }
        }

        string verArg = GetArg("-buildVersion");
        string versionName = (!string.IsNullOrEmpty(verArg) && !verArg.StartsWith("0.0.", StringComparison.Ordinal))
            ? verArg
            : "1.0." + buildNum;

        PlayerSettings.companyName = "KB-retro";
        PlayerSettings.productName = "Crow Country";
        PlayerSettings.SetApplicationIdentifier(BuildTargetGroup.Android, "com.kbretro.paiscoronario");
        PlayerSettings.applicationIdentifier = "com.kbretro.paiscoronario";

        PlayerSettings.SetScriptingBackend(BuildTargetGroup.Android, ScriptingImplementation.IL2CPP);
        PlayerSettings.SetIl2CppCompilerConfiguration(BuildTargetGroup.Android, Il2CppCompilerConfiguration.Release);
        PlayerSettings.Android.targetArchitectures = AndroidArchitecture.ARM64;
        PlayerSettings.Android.minSdkVersion = AndroidSdkVersions.AndroidApiLevel24;
        PlayerSettings.Android.targetSdkVersion = (AndroidSdkVersions)34;
        PlayerSettings.Android.bundleVersionCode = buildNum;
        PlayerSettings.bundleVersion = versionName;
        PlayerSettings.Android.resizableWindow = true;
        PlayerSettings.Android.startInFullscreen = true;
        PlayerSettings.Android.renderOutsideSafeArea = true;
        PlayerSettings.defaultInterfaceOrientation = UIOrientation.AutoRotation;
        PlayerSettings.allowedAutorotateToPortrait = false;
        PlayerSettings.allowedAutorotateToPortraitUpsideDown = false;
        PlayerSettings.allowedAutorotateToLandscapeLeft = true;
        PlayerSettings.allowedAutorotateToLandscapeRight = true;
        PlayerSettings.SetGraphicsAPIs(BuildTarget.Android, new[] { GraphicsDeviceType.OpenGLES3 });
        PlayerSettings.SetUseDefaultGraphicsAPIs(BuildTarget.Android, false);
        PlayerSettings.SetMobileMTRendering(BuildTargetGroup.Android, true);
        PlayerSettings.colorSpace = ColorSpace.Gamma;
        PlayerSettings.use32BitDisplayBuffer = true;
        PlayerSettings.gcIncremental = true;
        PlayerSettings.Android.optimizedFramePacing = true;

        bool generic = Environment.GetEnvironmentVariable("PAIS_CORONARIO_GENERIC") == "1"
            || Environment.GetCommandLineArgs().Contains("-generic");
        EditorUserBuildSettings.buildAppBundle = false;
        EditorUserBuildSettings.exportAsGoogleAndroidProject = false;
        PlayerSettings.Android.useAPKExpansionFiles = generic;

        UnityAndroidPortingKit.TierSettingsSync.CopyStandaloneTiersToAndroid();
        EnsureAlwaysIncludedShaders();
        if (generic)
        {
            SetGenericTexturesUncompressed();
        }
        ConfigureAndroidIcons();

        string[] scenes = EditorBuildSettings.scenes
            .Where(s => s.enabled)
            .Select(s => s.path)
            .ToArray();

        if (scenes.Length == 0)
        {
            scenes = new[] { "Assets/Scenes/Boot.unity" };
        }

        string outPath = GetArg("-customBuildPath");
        if (string.IsNullOrEmpty(outPath))
        {
            string outDir = Path.Combine(Directory.GetCurrentDirectory(), "Builds");
            Directory.CreateDirectory(outDir);
            outPath = Path.Combine(outDir, $"Crow Country v{versionName}.apk");
        }
        else
        {
            if (!outPath.EndsWith(".apk", StringComparison.OrdinalIgnoreCase))
            {
                outPath += ".apk";
            }
            string dir = Path.GetDirectoryName(outPath);
            if (!string.IsNullOrEmpty(dir)) Directory.CreateDirectory(dir);
        }

        var opts = new BuildPlayerOptions
        {
            scenes = scenes,
            locationPathName = outPath,
            target = BuildTarget.Android,
            options = BuildOptions.None
        };

        BuildReport report = BuildPipeline.BuildPlayer(opts);
        if (report.summary.result != BuildResult.Succeeded)
        {
            foreach (var step in report.steps)
            {
                foreach (var msg in step.messages)
                {
                    if (msg.type == LogType.Error || msg.type == LogType.Exception)
                    {
                        Debug.LogError($"[PaisCoronario-ERR] {step.name}: {msg.content}");
                    }
                }
            }
            throw new Exception("Android build failed: " + report.summary.result);
        }
        Debug.Log($"Build succeeded: {outPath} (v{versionName}, code={buildNum}, {report.summary.totalSize} bytes)");
    }

    private static Texture2D LoadIconTexture(string assetPath, bool alpha)
    {
        TextureImporter ti = AssetImporter.GetAtPath(assetPath) as TextureImporter;
        if (ti != null)
        {
            ti.textureType = TextureImporterType.Default;
            ti.npotScale = TextureImporterNPOTScale.None;
            ti.mipmapEnabled = false;
            ti.isReadable = true;
            ti.alphaIsTransparency = alpha;
            ti.sRGBTexture = true;
            ti.textureCompression = TextureImporterCompression.Uncompressed;
            ti.maxTextureSize = 1024;
            ti.SaveAndReimport();
        }
        return AssetDatabase.LoadAssetAtPath<Texture2D>(assetPath);
    }

    private static void ConfigureAndroidIcons()
    {
        AssetDatabase.Refresh();

        Texture2D legacyTex = LoadIconTexture("Assets/AppIcon/app_icon.png", true);
        Texture2D roundTex = LoadIconTexture("Assets/AppIcon/app_icon_round.png", true);
        Texture2D bgTex = LoadIconTexture("Assets/AppIcon/app_icon_adaptive_bg.png", false);
        Texture2D fgTex = LoadIconTexture("Assets/AppIcon/app_icon_adaptive_fg.png", true);

        if (legacyTex == null || roundTex == null || bgTex == null || fgTex == null)
        {
            throw new InvalidOperationException("[CrowCountry] Missing Android icon textures in Assets/AppIcon/");
        }

        PlayerSettings.SetIconsForTargetGroup(BuildTargetGroup.Unknown, new[] { legacyTex });

        var legacyIcons = PlayerSettings.GetPlatformIcons(BuildTargetGroup.Android, AndroidPlatformIconKind.Legacy);
        for (int i = 0; i < legacyIcons.Length; i++) legacyIcons[i].SetTexture(legacyTex);
        PlayerSettings.SetPlatformIcons(BuildTargetGroup.Android, AndroidPlatformIconKind.Legacy, legacyIcons);

        var roundIcons = PlayerSettings.GetPlatformIcons(BuildTargetGroup.Android, AndroidPlatformIconKind.Round);
        for (int i = 0; i < roundIcons.Length; i++) roundIcons[i].SetTexture(roundTex);
        PlayerSettings.SetPlatformIcons(BuildTargetGroup.Android, AndroidPlatformIconKind.Round, roundIcons);

        var adaptiveIcons = PlayerSettings.GetPlatformIcons(BuildTargetGroup.Android, AndroidPlatformIconKind.Adaptive);
        for (int i = 0; i < adaptiveIcons.Length; i++) adaptiveIcons[i].SetTextures(bgTex, fgTex);
        PlayerSettings.SetPlatformIcons(BuildTargetGroup.Android, AndroidPlatformIconKind.Adaptive, adaptiveIcons);

        Debug.Log("[CrowCountry] Configured Android Default, Legacy, Round, and Adaptive icons.");
    }

    private static void EnsureAlwaysIncludedShaders()
    {
        string[] names =
        {
            "SFBStandard",
            "SFB/CC01GrainCRTBrown",
            "SFB/CC02RedDitherPoster",
            "SFB/CC03BlurChromatic",
            "SFB/CC03BlurChromaticAlpha",
            "SFB/CC04NoiseColourVignette",
            "SFB/CC04NoiseColourVignetteAlpha",
            "Hidden/Flashback 94/Color Quantize",
            "Hidden/PaisCoronario/FSR1",
            "Hidden/PaisCoronario/FXAA",
            "Hidden/PaisCoronario/Filters",
            "Unlit/UIPixelate",
            "Unlit/TransparentColor",
            "Unlit/Transparent",
            "Standard",
            "Sprites/Default",
            "UI/Default",
            "TextMeshPro/Distance Field",
            "TextMeshPro/Mobile/Distance Field",
            "ProBuilder/Standard Vertex Color",
            "ProBuilder/UnlitVertexColor"
        };

        var gs = AssetDatabase.LoadAllAssetsAtPath("ProjectSettings/GraphicsSettings.asset").FirstOrDefault();
        if (gs == null) return;

        var so = new SerializedObject(gs);
        var prop = so.FindProperty("m_AlwaysIncludedShaders");
        if (prop == null) return;

        var existing = new System.Collections.Generic.HashSet<UnityEngine.Object>();
        for (int i = 0; i < prop.arraySize; i++)
        {
            var el = prop.GetArrayElementAtIndex(i).objectReferenceValue;
            if (el != null) existing.Add(el);
        }

        int added = 0;
        foreach (string n in names)
        {
            Shader s = Shader.Find(n);
            if (s != null && !existing.Contains(s))
            {
                int idx = prop.arraySize;
                prop.InsertArrayElementAtIndex(idx);
                prop.GetArrayElementAtIndex(idx).objectReferenceValue = s;
                existing.Add(s);
                added++;
            }
        }
        if (added > 0)
        {
            so.ApplyModifiedPropertiesWithoutUndo();
            AssetDatabase.SaveAssets();
            Debug.Log($"[CrowCountry] Added {added} shaders to AlwaysIncludedShaders.");
        }
    }

    public static void PrepareOnly()
    {
        EditorUserBuildSettings.SwitchActiveBuildTarget(BuildTargetGroup.Android, BuildTarget.Android);
        bool generic = Environment.GetEnvironmentVariable("PAIS_CORONARIO_GENERIC") == "1";
        PlayerSettings.Android.useAPKExpansionFiles = generic;
        UnityAndroidPortingKit.TierSettingsSync.CopyStandaloneTiersToAndroid();
        EnsureAlwaysIncludedShaders();
        if (generic)
        {
            SetGenericTexturesUncompressed();
        }
        ConfigureAndroidIcons();
        AssetDatabase.SaveAssets();
        Debug.Log("[CrowCountry] PrepareOnly finished cleanly.");
    }

    private static void SetGenericTexturesUncompressed()
    {
        string[] guids = AssetDatabase.FindAssets("t:Texture2D", new[] { "Assets" });
        int changed = 0;
        foreach (string guid in guids)
        {
            string path = AssetDatabase.GUIDToAssetPath(guid);
            if (string.IsNullOrEmpty(path) || path.StartsWith("Assets/AppIcon/", StringComparison.OrdinalIgnoreCase))
                continue;
            var ti = AssetImporter.GetAtPath(path) as TextureImporter;
            if (ti == null) continue;
            var ps = ti.GetPlatformTextureSettings("Android");
            if (ps.overridden && ps.format == TextureImporterFormat.RGBA32
                && ps.textureCompression == TextureImporterCompression.Uncompressed
                && ti.npotScale == TextureImporterNPOTScale.None)
            {
                continue;
            }
            ps.overridden = true;
            ps.format = TextureImporterFormat.RGBA32;
            ps.maxTextureSize = 8192;
            ps.textureCompression = TextureImporterCompression.Uncompressed;
            ti.SetPlatformTextureSettings(ps);
            ti.npotScale = TextureImporterNPOTScale.None;
            ti.SaveAndReimport();
            changed++;
            if (changed % 100 == 0)
            {
                EditorUtility.UnloadUnusedAssetsImmediate();
                GC.Collect();
            }
        }
        EditorUtility.UnloadUnusedAssetsImmediate();
        Debug.Log($"[CrowCountry] Configured {changed} textures as RGBA32 Uncompressed for OBB stripping.");
    }

    private static string GetArg(string name)
    {
        string[] args = Environment.GetCommandLineArgs();
        for (int i = 0; i < args.Length - 1; i++)
        {
            if (args[i] == name) return args[i + 1];
        }
        return null;
    }
}
