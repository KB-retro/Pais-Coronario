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
        string runEnv = Environment.GetEnvironmentVariable("GITHUB_RUN_NUMBER");
        if (!string.IsNullOrEmpty(runEnv) && int.TryParse(runEnv, out int parsedRun) && parsedRun > 0)
        {
            buildNum = parsedRun;
        }
        string versionName = "1.0." + buildNum;

        PlayerSettings.SetScriptingBackend(BuildTargetGroup.Android, ScriptingImplementation.IL2CPP);
        PlayerSettings.SetIl2CppCompilerConfiguration(BuildTargetGroup.Android, Il2CppCompilerConfiguration.Release);
        PlayerSettings.Android.targetArchitectures = AndroidArchitecture.ARM64;
        PlayerSettings.Android.minSdkVersion = AndroidSdkVersions.AndroidApiLevel24;
        PlayerSettings.Android.targetSdkVersion = (AndroidSdkVersions)34;
        PlayerSettings.Android.bundleVersionCode = buildNum;
        PlayerSettings.bundleVersion = versionName;
        PlayerSettings.SetGraphicsAPIs(BuildTarget.Android, new[] { GraphicsDeviceType.OpenGLES3 });
        PlayerSettings.SetUseDefaultGraphicsAPIs(BuildTarget.Android, false);
        PlayerSettings.SetMobileMTRendering(BuildTargetGroup.Android, true);
        PlayerSettings.colorSpace = ColorSpace.Gamma;
        PlayerSettings.applicationIdentifier = "com.kbretro.paiscoronario";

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
            string dir = Path.GetDirectoryName(outPath);
            string file = $"PaisCoronario-v{versionName}.apk";
            outPath = string.IsNullOrEmpty(dir) ? file : Path.Combine(dir, file);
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
