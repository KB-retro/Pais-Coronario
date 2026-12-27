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
        private float _nextControlModeCheck;

        private void OnSceneLoaded(Scene scene, LoadSceneMode mode)
        {
            ApplyInvariantCulture();
            ApplyFrameRate();
            Input.simulateMouseWithTouches = false;
            AttachPostFXToCameras();
            ApplyNativeFilterSettings();
            ApplyResponsiveAspect();
            RebindUnsupportedShaders();
            EnforceControllerMode();
            _nextShaderCheck = Time.realtimeSinceStartup + 1.0f;
            _nextControlModeCheck = Time.realtimeSinceStartup + 0.25f;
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
                ApplyNativeFilterSettings();
                ApplyResponsiveAspect();
                RebindUnsupportedShaders();
            }
            if (Time.realtimeSinceStartup >= _nextControlModeCheck)
            {
                _nextControlModeCheck = Time.realtimeSinceStartup + 0.5f;
                EnforceControllerMode();
            }
        }

#if UNITY_ANDROID && !UNITY_EDITOR
        private static bool _ctrlModeReflected;
        private static PropertyInfo _pmGlobalVarsProp;
        private static MethodInfo _pmFindFsmIntMethod;
        private static MethodInfo _pmFindFsmBoolMethod;
        private static FieldInfo _kocIsKeyboardField;
        private static AndroidJavaClass _juegoActivityCls;
#endif
        private static bool _combatControlsClassic;
        private static bool _shootReloadSwapped;

        public static bool GetCombatControlsClassic() => _combatControlsClassic;
        public static bool GetShootReloadSwapped() => _shootReloadSwapped;

        /// <summary>Returns Crow Country Control Mode matching the device/user setting:
        /// 1 = PlayStation, 2 = Xbox, 4 = Nintendo (RG477M / Switch / Odin 2 NS).
        /// All values are &gt; 0 so EveryScenePrefab's Forced Console? check deactivates its override loop.</summary>
        public static int GetTargetControlMode()
        {
#if UNITY_ANDROID && !UNITY_EDITOR
            int pref = ReadLauncherInt("PC_PadLayout", 0);
            if (pref == 1) return 2; // Xbox
            if (pref == 2) return 4; // Nintendo
            if (pref == 3) return 1; // PlayStation
            try
            {
                if (_juegoActivityCls == null)
                {
                    _juegoActivityCls = new AndroidJavaClass("es.kbretro.paiscoronario.JuegoActivity");
                }
                int autoMode = _juegoActivityCls.GetStatic<int>("padLayoutAuto");
                if (autoMode == 0) return 1;
                if (autoMode == 1 || autoMode == 2 || autoMode == 4) return autoMode;
            }
            catch (Exception) { }
#endif
            return 2; // Default Xbox ABXY
        }

        private static void SetFsmIntIfNeeded(object globals, string varName, int target)
        {
#if UNITY_ANDROID && !UNITY_EDITOR
            object fsmInt = _pmFindFsmIntMethod.Invoke(globals, new object[] { varName });
            if (fsmInt == null) return;
            PropertyInfo valProp = fsmInt.GetType().GetProperty("Value", BindingFlags.Public | BindingFlags.Instance);
            if (valProp != null && valProp.CanRead && valProp.CanWrite)
            {
                int cur = Convert.ToInt32(valProp.GetValue(fsmInt, null));
                if (cur != target)
                {
                    valProp.SetValue(fsmInt, target, null);
                }
            }
#endif
        }

        private static void EnforceControllerMode()
        {
#if UNITY_ANDROID && !UNITY_EDITOR
            try
            {
                if (!_ctrlModeReflected)
                {
                    _ctrlModeReflected = true;
                    Type fsmVarsType = Type.GetType("HutongGames.PlayMaker.FsmVariables, PlayMaker");
                    if (fsmVarsType == null)
                    {
                        foreach (Assembly asm in AppDomain.CurrentDomain.GetAssemblies())
                        {
                            fsmVarsType = asm.GetType("HutongGames.PlayMaker.FsmVariables");
                            if (fsmVarsType != null) break;
                        }
                    }
                    if (fsmVarsType != null)
                    {
                        _pmGlobalVarsProp = fsmVarsType.GetProperty("GlobalVariables", BindingFlags.Public | BindingFlags.Static);
                        _pmFindFsmIntMethod = fsmVarsType.GetMethod("FindFsmInt", new[] { typeof(string) });
                        _pmFindFsmBoolMethod = fsmVarsType.GetMethod("FindFsmBool", new[] { typeof(string) });
                    }

                    Type kocType = Type.GetType("com.sfbgames.playmaker.KeyboardOrControllerCheck, Assembly-CSharp");
                    if (kocType == null)
                    {
                        foreach (Assembly asm in AppDomain.CurrentDomain.GetAssemblies())
                        {
                            kocType = asm.GetType("com.sfbgames.playmaker.KeyboardOrControllerCheck");
                            if (kocType != null) break;
                        }
                    }
                    if (kocType != null)
                    {
                        _kocIsKeyboardField = kocType.GetField("isKeyboard", BindingFlags.Public | BindingFlags.Static);
                    }
                }

                if (_kocIsKeyboardField != null)
                {
                    _kocIsKeyboardField.SetValue(null, false);
                }

                if (_pmGlobalVarsProp != null && _pmFindFsmIntMethod != null)
                {
                    object globals = _pmGlobalVarsProp.GetValue(null, null);
                    if (globals != null)
                    {
                        int target = GetTargetControlMode();
                        // Write Control Mode Console (> 0) first so EveryScenePrefab's Forced Console?
                        // transitions to Set to Forced -> Deactivate instead of resetting Control Mode to Xbox (2).
                        SetFsmIntIfNeeded(globals, "Control Mode Console", target);
                        SetFsmIntIfNeeded(globals, "Control Mode", target);

                        if (_pmFindFsmBoolMethod != null)
                        {
                            object combatBool = _pmFindFsmBoolMethod.Invoke(globals, new object[] { "SETTINGSCombatControls" });
                            if (combatBool != null)
                            {
                                PropertyInfo vp = combatBool.GetType().GetProperty("Value", BindingFlags.Public | BindingFlags.Instance);
                                if (vp != null && vp.CanRead) _combatControlsClassic = Convert.ToBoolean(vp.GetValue(combatBool, null));
                            }
                            object srBool = _pmFindFsmBoolMethod.Invoke(globals, new object[] { "SETTINGSShootReload" });
                            if (srBool != null)
                            {
                                PropertyInfo vp = srBool.GetType().GetProperty("Value", BindingFlags.Public | BindingFlags.Instance);
                                if (vp != null && vp.CanRead) _shootReloadSwapped = Convert.ToBoolean(vp.GetValue(srBool, null));
                            }
                        }
                    }
                }
            }
            catch (Exception) { }
#endif
        }

        public void ReloadLauncherPrefs(string _)
        {
            ApplyFrameRate();
            AttachPostFXToCameras();
            ApplyNativeFilterSettings();
            ApplyResponsiveAspect();
            EnforceControllerMode();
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

        public static void ApplyNativeFilterSettings()
        {
#if UNITY_ANDROID && !UNITY_EDITOR
            bool nativeOn = ReadLauncherBool("PC_NativeFilter", true);
            if (ReadLauncherInt("PC_Upscaler", 0) > 0 || ReadLauncherInt("PC_VisualFilter", 0) > 0)
            {
                nativeOn = false;
            }
            bool crtOn = ReadLauncherBool("PC_CrtFilter", true);
            bool psxOn = ReadLauncherBool("PC_PsxDither", true);
            var behaviours = FindObjectsOfType<MonoBehaviour>(true);
            for (int i = 0; i < behaviours.Length; i++)
            {
                var b = behaviours[i];
                if (b == null) continue;
                var t = b.GetType();
                if (t.Name != "CrowCountryCamEffect") continue;
                SetBoolField(t, b, "enableSFBFilter", crtOn);
                SetBoolField(t, b, "enableCRTBlurFilter", crtOn);
                SetBoolField(t, b, "enableCRTPostFilter", crtOn);
                SetBoolField(t, b, "enablePSXFilter", psxOn);
                if (!nativeOn)
                {
                    var cam = b.GetComponent<Camera>();
                    if (cam != null && cam.targetTexture != null)
                    {
                        cam.targetTexture = null;
                    }
                }
                b.enabled = nativeOn;
            }
#endif
        }

        private static void SetBoolField(Type t, object target, string fieldName, bool value)
        {
            var fi = t.GetField(fieldName, BindingFlags.Public | BindingFlags.Instance);
            if (fi != null && fi.FieldType == typeof(bool))
            {
                fi.SetValue(target, value);
            }
        }

        private static void AttachPostFXToCameras()
        {
            var cams = FindObjectsOfType<Camera>(true);
            for (int i = 0; i < cams.Length; i++)
            {
                var c = cams[i];
                if (c == null || c == _letterboxClearCam) continue;
                bool hasCamFx = c.gameObject.GetComponent("CrowCountryCamEffect") != null;
                if (c.targetTexture != null && !hasCamFx) continue;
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

        private static Camera _letterboxClearCam;
        public static Rect CurrentViewport { get; private set; } = new Rect(0f, 0f, 1f, 1f);
        private const float DesignAspect = 16f / 9f;
        private static readonly Dictionary<int, float> _origFov = new Dictionary<int, float>();
        private static readonly Dictionary<int, float> _origOrtho = new Dictionary<int, float>();

        public static void ApplyResponsiveAspect()
        {
            float screenAspect = (float)Screen.width / Mathf.Max(1, Screen.height);
            int aspectMode = ReadLauncherInt("PC_AspectMode", 0);
            float targetAspect = screenAspect;
            if (aspectMode == 1) targetAspect = 16f / 9f;
            else if (aspectMode == 2) targetAspect = 4f / 3f;

            Rect viewport = new Rect(0f, 0f, 1f, 1f);
            if (aspectMode != 0)
            {
                if (screenAspect > targetAspect + 0.01f)
                {
                    // Pillarbox (barras negras a los lados, p. ej. 4:3 en pantalla 16:9 / 20:9)
                    float w = targetAspect / screenAspect;
                    viewport = new Rect((1f - w) * 0.5f, 0f, w, 1f);
                }
                else if (screenAspect < targetAspect - 0.01f)
                {
                    // Letterbox (barras negras arriba y abajo, p. ej. 16:9 en pantalla 4:3)
                    float h = screenAspect / targetAspect;
                    viewport = new Rect(0f, (1f - h) * 0.5f, 1f, h);
                }
            }

            CurrentViewport = viewport;
            EnsureLetterboxClearCamera(viewport.width < 0.999f || viewport.height < 0.999f);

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
                    b.SendMessage("RebuildRenderTexturesForAspect", targetAspect, SendMessageOptions.DontRequireReceiver);
                }
            }

            // 2. Sync active cameras to real aspect ratio + Vert+ FOV (prevents 4:3 side cropping) + viewport rect
            var cams = FindObjectsOfType<Camera>(true);
            for (int i = 0; i < cams.Length; i++)
            {
                var c = cams[i];
                if (c == null || c == _letterboxClearCam) continue;
                bool hasCamFx = c.gameObject.GetComponent("CrowCountryCamEffect") != null;
                if (c.targetTexture != null && !hasCamFx) continue;
                bool usePostFxViewport = hasCamFx || c.GetComponent<PaisCoronarioPostFX>() != null;
                c.aspect = targetAspect;
                c.rect = usePostFxViewport ? new Rect(0f, 0f, 1f, 1f) : viewport;

                int cid = c.GetInstanceID();
                if (c.orthographic)
                {
                    if (!_origOrtho.TryGetValue(cid, out float origOrtho))
                    {
                        origOrtho = c.orthographicSize;
                        _origOrtho[cid] = origOrtho;
                    }
                    c.orthographicSize = (targetAspect < DesignAspect - 0.01f)
                        ? origOrtho * (DesignAspect / targetAspect)
                        : origOrtho;
                }
                else
                {
                    if (!_origFov.TryGetValue(cid, out float origFov))
                    {
                        origFov = c.fieldOfView;
                        _origFov[cid] = origFov;
                    }
                    if (targetAspect < DesignAspect - 0.01f)
                    {
                        float halfRad = origFov * 0.5f * Mathf.Deg2Rad;
                        float halfHFov = Mathf.Atan(Mathf.Tan(halfRad) * DesignAspect);
                        c.fieldOfView = 2f * Mathf.Atan(Mathf.Tan(halfHFov) / targetAspect) * Mathf.Rad2Deg;
                    }
                    else
                    {
                        c.fieldOfView = origFov;
                    }
                }
            }
        }

        private static void EnsureLetterboxClearCamera(bool needed)
        {
            if (!needed)
            {
                if (_letterboxClearCam != null)
                {
                    _letterboxClearCam.enabled = false;
                }
                return;
            }
            if (_letterboxClearCam == null)
            {
                var go = new GameObject("PaisCoronario_LetterboxClear");
                DontDestroyOnLoad(go);
                _letterboxClearCam = go.AddComponent<Camera>();
                _letterboxClearCam.depth = -1000f;
                _letterboxClearCam.cullingMask = 0;
                _letterboxClearCam.clearFlags = CameraClearFlags.SolidColor;
                _letterboxClearCam.backgroundColor = Color.black;
                _letterboxClearCam.rect = new Rect(0f, 0f, 1f, 1f);
                _letterboxClearCam.useOcclusionCulling = false;
                _letterboxClearCam.allowHDR = false;
                _letterboxClearCam.allowMSAA = false;
            }
            _letterboxClearCam.enabled = true;
        }
    }
}
