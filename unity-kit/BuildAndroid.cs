using System;
using System.IO;
using System.Linq;
using UnityEditor;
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
        PlayerSettings.productName = "País Coronario";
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

        EditorUserBuildSettings.buildAppBundle = false;
        EditorUserBuildSettings.exportAsGoogleAndroidProject = false;

        UnityAndroidPortingKit.TierSettingsSync.CopyStandaloneTiersToAndroid();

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
            outPath = Path.Combine(outDir, $"PaisCoronario-v{versionName}.apk");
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
