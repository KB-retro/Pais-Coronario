using System;
using System.Globalization;
using System.Threading;
using UnityEngine;
using UnityEngine.SceneManagement;
using UnityEngine.UI;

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

        private void OnSceneLoaded(Scene scene, LoadSceneMode mode)
        {
            ApplyInvariantCulture();
            ApplyFrameRate();
            Input.simulateMouseWithTouches = false;
            ApplyResponsiveAspect();
        }

        private void Update()
        {
            if (Screen.width != _lastWidth || Screen.height != _lastHeight)
            {
                _lastWidth = Screen.width;
                _lastHeight = Screen.height;
                ApplyResponsiveAspect();
            }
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

        public static int ReadLauncherInt(string key, int fallback)
        {
#if UNITY_ANDROID && !UNITY_EDITOR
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

        public static void ApplyResponsiveAspect()
        {
            float aspect = (float)Screen.width / Mathf.Max(1, Screen.height);
            int aspectMode = ReadLauncherInt("PC_AspectMode", 0);
            if (aspectMode == 1) aspect = 16f / 9f;
            else if (aspectMode == 2) aspect = 4f / 3f;

            var scalers = FindObjectsOfType<CanvasScaler>(true);
            for (int i = 0; i < scalers.Length; i++)
            {
                var s = scalers[i];
                if (s != null && s.uiScaleMode == CanvasScaler.ScaleMode.ScaleWithScreenSize)
                {
                    s.screenMatchMode = CanvasScaler.ScreenMatchMode.Expand;
                }
            }

            var cams = FindObjectsOfType<Camera>(true);
            for (int i = 0; i < cams.Length; i++)
            {
                var c = cams[i];
                if (c != null && c.targetTexture == null)
                {
                    c.aspect = aspect;
                }
            }

            // Notify CrowCountryCamEffect if present in scene without hard compile-time dependency
            var behaviours = FindObjectsOfType<MonoBehaviour>(true);
            for (int i = 0; i < behaviours.Length; i++)
            {
                var b = behaviours[i];
                if (b != null && b.GetType().Name == "CrowCountryCamEffect")
                {
                    b.SendMessage("RebuildRenderTexturesForAspect", aspect, SendMessageOptions.DontRequireReceiver);
                }
            }
        }
    }
}
