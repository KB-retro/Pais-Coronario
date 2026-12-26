using System;
using System.Collections.Generic;
using System.Globalization;
using System.IO;
using System.Reflection;
using System.Threading;
using UnityEngine;
using UnityEngine.SceneManagement;

namespace PaisCoronario.AndroidPort
{
    public class AndroidPortBootstrap : MonoBehaviour
    {
        private static AndroidPortBootstrap _instance;
        private int _lastWidth;
        private int _lastHeight;

        [RuntimeInitializeOnLoadMethod(RuntimeInitializeLoadType.BeforeSceneLoad)]
        private static void Init()
        {
            ApplyInvariantCulture();
            Input.simulateMouseWithTouches = false;
            ApplyFrameRate();

            if (_instance == null)
            {
                var go = new GameObject("PaisCoronario_AndroidBootstrap");
                DontDestroyOnLoad(go);
                _instance = go.AddComponent<AndroidPortBootstrap>();
                go.AddComponent<CrowCountryTouchControls>();
                go.AddComponent<CrowCountryCheats>();
            }
        }

        private void OnEnable()
        {
            SceneManager.sceneLoaded += OnSceneLoaded;
        }

        private void OnDisable()
        {
            SceneManager.sceneLoaded -= OnSceneLoaded;
        }

        private float _nextShaderCheck;

        private void OnSceneLoaded(Scene scene, LoadSceneMode mode)
        {
            ApplyInvariantCulture();
            ApplyFrameRate();
            Input.simulateMouseWithTouches = false;
            ApplyResponsiveAspect();
            AttachPostFXToCameras();
            RebindUnsupportedShaders();
            _nextShaderCheck = Time.realtimeSinceStartup + 1.0f;
        }

        private void Update()
        {
            if (Screen.width != _lastWidth || Screen.height != _lastHeight)
            {
                _lastWidth = Screen.width;
                _lastHeight = Screen.height;
                ApplyResponsiveAspect();
            }
            if (_nextShaderCheck > 0f && Time.realtimeSinceStartup >= _nextShaderCheck)
            {
                _nextShaderCheck = 0f;
                AttachPostFXToCameras();
                RebindUnsupportedShaders();
            }
        }

        public void ReloadLauncherPrefs(string _)
        {
            ApplyFrameRate();
            ApplyResponsiveAspect();
            AttachPostFXToCameras();
            var tc = GetComponent<CrowCountryTouchControls>();
            if (tc != null)
            {
                tc.SendMessage("RefreshPrefs", SendMessageOptions.DontRequireReceiver);
            }
            var cheats = GetComponent<CrowCountryCheats>();
            if (cheats != null)
            {
                cheats.SendMessage("RefreshPrefs", SendMessageOptions.DontRequireReceiver);
            }
            var fxList = FindObjectsOfType<PaisCoronarioPostFX>(true);
            for (int i = 0; i < fxList.Length; i++)
            {
                if (fxList[i] != null) fxList[i].RefreshPrefs();
            }
        }

        private static void AttachPostFXToCameras()
        {
            var cams = FindObjectsOfType<Camera>(true);
            for (int i = 0; i < cams.Length; i++)
            {
                var c = cams[i];
                if (c == null || c.targetTexture != null) continue;
                var fx = c.GetComponent<PaisCoronarioPostFX>();
                if (fx == null)
                {
                    fx = c.gameObject.AddComponent<PaisCoronarioPostFX>();
                }
                else
                {
                    fx.RefreshPrefs();
                }
            }
        }

        private static void RebindUnsupportedShaders()
        {
#if UNITY_ANDROID && !UNITY_EDITOR
            var mats = Resources.FindObjectsOfTypeAll<Material>();
            for (int i = 0; i < mats.Length; i++)
            {
                var m = mats[i];
                if (m == null || m.shader == null || m.shader.isSupported) continue;
                string name = m.shader.name;
                Shader replacement = Shader.Find(name);
                if (replacement == null || !replacement.isSupported)
                {
                    replacement = name.IndexOf("Transparent", StringComparison.OrdinalIgnoreCase) >= 0
                        ? Shader.Find("Unlit/Transparent")
                        : Shader.Find("Standard");
                }
                if (replacement != null && replacement.isSupported)
                {
                    m.shader = replacement;
                }
            }
#endif
        }

        private static void ApplyInvariantCulture()
        {
            CultureInfo.DefaultThreadCurrentCulture = CultureInfo.InvariantCulture;
            CultureInfo.DefaultThreadCurrentUICulture = CultureInfo.InvariantCulture;
            Thread.CurrentThread.CurrentCulture = CultureInfo.InvariantCulture;
            Thread.CurrentThread.CurrentUICulture = CultureInfo.InvariantCulture;
        }

        private static void ApplyFrameRate()
        {
#if UNITY_ANDROID && !UNITY_EDITOR
            QualitySettings.vSyncCount = 0;
            int target = ReadLauncherInt("PC_TargetFps", PlayerPrefs.GetInt("PC_TargetFps", 60));
            Application.targetFrameRate = target > 0 ? target : 60;
#endif
        }

        private static Dictionary<string, string> ReadLauncherProps()
        {
#if UNITY_ANDROID && !UNITY_EDITOR
            try
            {
                using (var unityPlayer = new AndroidJavaClass("com.unity3d.player.UnityPlayer"))
                using (var activity = unityPlayer.GetStatic<AndroidJavaObject>("currentActivity"))
                using (var filesDir = activity.Call<AndroidJavaObject>("getFilesDir"))
                {
                    string path = Path.Combine(filesDir.Call<string>("getAbsolutePath"), "pais_coronario_prefs.properties");
                    if (File.Exists(path))
                    {
                        var dict = new Dictionary<string, string>(StringComparer.Ordinal);
                        string[] lines = File.ReadAllLines(path);
                        for (int i = 0; i < lines.Length; i++)
                        {
                            string line = lines[i];
                            if (string.IsNullOrEmpty(line)) continue;
                            int eq = line.IndexOf('=');
                            if (eq > 0)
                            {
                                dict[line.Substring(0, eq)] = line.Substring(eq + 1);
                            }
                        }
                        return dict;
                    }
                }
            }
            catch (Exception) { }
#endif
            return null;
        }

        public static int ReadLauncherInt(string key, int fallback)
        {
#if UNITY_ANDROID && !UNITY_EDITOR
            var props = ReadLauncherProps();
            if (props != null && props.TryGetValue(key, out string val) && int.TryParse(val, out int parsed))
            {
                return parsed;
            }
            try
            {
                using (var unityPlayer = new AndroidJavaClass("com.unity3d.player.UnityPlayer"))
                using (var activity = unityPlayer.GetStatic<AndroidJavaObject>("currentActivity"))
                using (var prefs = activity.Call<AndroidJavaObject>("getSharedPreferences", "pais_coronario_prefs", 0))
                {
                    return prefs.Call<int>("getInt", key, fallback);
                }
            }
            catch (Exception) { }
#endif
            return fallback;
        }

        public static bool ReadLauncherBool(string key, bool fallback)
        {
#if UNITY_ANDROID && !UNITY_EDITOR
            var props = ReadLauncherProps();
            if (props != null && props.TryGetValue(key, out string val) && bool.TryParse(val, out bool parsed))
            {
                return parsed;
            }
            try
            {
                using (var unityPlayer = new AndroidJavaClass("com.unity3d.player.UnityPlayer"))
                using (var activity = unityPlayer.GetStatic<AndroidJavaObject>("currentActivity"))
                using (var prefs = activity.Call<AndroidJavaObject>("getSharedPreferences", "pais_coronario_prefs", 0))
                {
                    return prefs.Call<bool>("getBoolean", key, fallback);
                }
            }
            catch (Exception) { }
#endif
            return fallback;
        }

        public static string ReadLauncherString(string key, string fallback)
        {
#if UNITY_ANDROID && !UNITY_EDITOR
            var props = ReadLauncherProps();
            if (props != null && props.TryGetValue(key, out string val))
            {
                return val ?? fallback;
            }
            try
            {
                using (var unityPlayer = new AndroidJavaClass("com.unity3d.player.UnityPlayer"))
                using (var activity = unityPlayer.GetStatic<AndroidJavaObject>("currentActivity"))
                using (var prefs = activity.Call<AndroidJavaObject>("getSharedPreferences", "pais_coronario_prefs", 0))
                {
                    return prefs.Call<string>("getString", key, fallback) ?? fallback;
                }
            }
            catch (Exception) { }
#endif
            return fallback;
        }

        public static void ApplyResponsiveAspect()
        {
            float aspect = (float)Screen.width / Mathf.Max(1, Screen.height);
            int aspectMode = ReadLauncherInt("PC_AspectMode", 0);
            if (aspectMode == 1) aspect = 16f / 9f;
            else if (aspectMode == 2) aspect = 4f / 3f;

            // 1. Expand all CanvasScalers (via reflection so com.unity.ugui is optional at compile time)
            var behaviours = FindObjectsOfType<MonoBehaviour>(true);
            for (int i = 0; i < behaviours.Length; i++)
            {
                var b = behaviours[i];
                if (b == null) continue;
                var t = b.GetType();
                if (t.FullName == "UnityEngine.UI.CanvasScaler")
                {
                    PropertyInfo uiScale = t.GetProperty("uiScaleMode");
                    PropertyInfo matchMode = t.GetProperty("screenMatchMode");
                    if (uiScale != null && matchMode != null && Convert.ToInt32(uiScale.GetValue(b, null)) == 1)
                    {
                        matchMode.SetValue(b, 1, null); // ScreenMatchMode.Expand = 1
                    }
                }
                else if (t.Name == "CrowCountryCamEffect")
                {
                    b.SendMessage("RebuildRenderTexturesForAspect", aspect, SendMessageOptions.DontRequireReceiver);
                }
            }

            // 2. Sync active cameras to native aspect ratio
            var cams = FindObjectsOfType<Camera>(true);
            for (int i = 0; i < cams.Length; i++)
            {
                var c = cams[i];
                if (c != null && c.targetTexture == null)
                {
                    c.aspect = aspect;
                }
            }
        }
    }
}
