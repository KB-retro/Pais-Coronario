using System.Globalization;
using System.Threading;
using UnityEngine;
using UnityEngine.SceneManagement;
using UnityEngine.UI;
using com.sfbgames.crowcountry;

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
            int target = PlayerPrefs.GetInt("PC_TargetFps", 60);
            Application.targetFrameRate = target > 0 ? target : 60;
#endif
        }

        public static void ApplyResponsiveAspect()
        {
            float aspect = (float)Screen.width / Mathf.Max(1, Screen.height);

            // 1. Expand all CanvasScalers so 4:3, 8:7, 16:9 and 20:9 never clip UI
            var scalers = FindObjectsOfType<CanvasScaler>(true);
            for (int i = 0; i < scalers.Length; i++)
            {
                var s = scalers[i];
                if (s != null && s.uiScaleMode == CanvasScaler.ScaleMode.ScaleWithScreenSize)
                {
                    s.screenMatchMode = CanvasScaler.ScreenMatchMode.Expand;
                }
            }

            // 2. Sync main/active cameras and CrowCountryCamEffect RenderTextures to native aspect ratio
            var cams = FindObjectsOfType<Camera>(true);
            for (int i = 0; i < cams.Length; i++)
            {
                var c = cams[i];
                if (c != null && c.targetTexture == null)
                {
                    c.aspect = aspect;
                }
            }

            var effects = FindObjectsOfType<CrowCountryCamEffect>(true);
            for (int i = 0; i < effects.Length; i++)
            {
                if (effects[i] != null)
                {
                    effects[i].SendMessage("RebuildRenderTexturesForAspect", aspect, SendMessageOptions.DontRequireReceiver);
                }
            }
        }
    }
}
