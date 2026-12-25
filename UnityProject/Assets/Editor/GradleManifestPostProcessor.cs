using System.IO;
using UnityEditor.Android;

namespace UnityAndroidPortingKit
{
    /// <summary>
    /// Unity 2021+ overwrites android:resizeableActivity="false" on UnityPlayerActivity
    /// when exporting the Gradle project, forcing 16:9 letterboxing on 8:7 / 4:3 screens.
    /// Drop this script in Assets/Editor/ to patch both manifests before Gradle builds.
    /// </summary>
    public class GradleManifestPostProcessor : IPostGenerateGradleAndroidProject
    {
        public int callbackOrder => 999;

        public void OnPostGenerateGradleAndroidProject(string path)
        {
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
