using System;
using System.IO;
using UnityEditor.Android;
using UnityEngine;

namespace UnityAndroidPortingKit
{
    /// <summary>
    /// Unity 2021+ removed Assets/Plugins/Android/res and overwrites
    /// android:resizeableActivity="false" on UnityPlayerActivity when exporting Gradle.
    /// Copies launcher drawables into unityLibrary/src/main/res/drawable-nodpi and patches manifests.
    /// </summary>
    public class GradleManifestPostProcessor : IPostGenerateGradleAndroidProject
    {
        public int callbackOrder => 999;

        public void OnPostGenerateGradleAndroidProject(string path)
        {
            string[] drawableSources =
            {
                Path.GetFullPath(Path.Combine(Application.dataPath, "../LauncherRes/drawable-nodpi")),
                Path.GetFullPath(Path.Combine(Application.dataPath, "../../launcher/res/drawable-nodpi"))
            };

            string srcDir = null;
            foreach (string candidate in drawableSources)
            {
                if (Directory.Exists(candidate))
                {
                    srcDir = candidate;
                    break;
                }
            }

            int copied = 0;
            if (!string.IsNullOrEmpty(srcDir))
            {
                string dstDir = Path.Combine(path, "src/main/res/drawable-nodpi");
                Directory.CreateDirectory(dstDir);
                foreach (string file in Directory.GetFiles(srcDir))
                {
                    string ext = Path.GetExtension(file).ToLowerInvariant();
                    if (ext != ".png" && ext != ".jpg" && ext != ".jpeg") continue;
                    File.Copy(file, Path.Combine(dstDir, Path.GetFileName(file)), true);
                    copied++;
                }
            }

            if (copied == 0)
            {
                throw new InvalidOperationException("[PaisCoronario] No launcher drawables found");
            }
            Debug.Log($"[PaisCoronario] Copied {copied} launcher drawables from {srcDir} into Gradle project");

            string[] rawSources =
            {
                Path.GetFullPath(Path.Combine(Application.dataPath, "../LauncherRes/raw")),
                Path.GetFullPath(Path.Combine(Application.dataPath, "../../launcher/res/raw"))
            };
            string rawSrcDir = null;
            foreach (string candidate in rawSources)
            {
                if (Directory.Exists(candidate))
                {
                    rawSrcDir = candidate;
                    break;
                }
            }
            if (!string.IsNullOrEmpty(rawSrcDir))
            {
                string rawDstDir = Path.Combine(path, "src/main/res/raw");
                Directory.CreateDirectory(rawDstDir);
                int rawCopied = 0;
                foreach (string file in Directory.GetFiles(rawSrcDir))
                {
                    if (Path.GetExtension(file).ToLowerInvariant() != ".mp4") continue;
                    File.Copy(file, Path.Combine(rawDstDir, Path.GetFileName(file)), true);
                    rawCopied++;
                }
                Debug.Log($"[PaisCoronario] Copied {rawCopied} launcher raw assets from {rawSrcDir} into Gradle project");
            }

            string[] manifests =
            {
                Path.Combine(path, "src/main/AndroidManifest.xml"),
                Path.Combine(path, "../launcher/src/main/AndroidManifest.xml")
            };

            foreach (string mf in manifests)
            {
                if (!File.Exists(mf)) continue;
                string txt = File.ReadAllText(mf)
                    .Replace("android:resizeableActivity=\"false\"", "android:resizeableActivity=\"true\"")
                    .Replace("android:screenOrientation=\"landscape\"", "android:screenOrientation=\"sensorLandscape\"");
                File.WriteAllText(mf, txt);
            }
        }
    }
}
