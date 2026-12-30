using System;
using System.Collections;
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
        private Camera _mainCam;

        [RuntimeInitializeOnLoadMethod(RuntimeInitializeLoadType.BeforeSceneLoad)]
        private static void Init()
        {
            ApplyInvariantCulture();
            Input.simulateMouseWithTouches = false;
            RefreshCachedPrefs();
            ApplyLauncherLanguage(false);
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

        private void Awake()
        {
            useGUILayout = false;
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
            RefreshCachedPrefs();
            ApplyLauncherLanguage(false);
            ApplyFrameRate();
            Input.simulateMouseWithTouches = false;
            _mainCam = null;
            AttachPostFXToCameras();
            ApplyNativeFilterSettings();
            ApplyResponsiveAspect();
            RebindUnsupportedShaders();
            EnforceControllerMode();
            CacheGameplayFilterFromAssets();
            CheckPendingSidecarRestore(scene);
            _barrasAjustadas.Clear();
            _barChecksLeft = 2;
            _nextBarFix = Time.realtimeSinceStartup + 0.15f;
            _nextShaderCheck = Time.realtimeSinceStartup + 0.12f;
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
                ApplyLauncherLanguage(false);
                AttachPostFXToCameras();
                ApplyNativeFilterSettings();
                ApplyResponsiveAspect();
            }
            if (Time.realtimeSinceStartup >= _nextControlModeCheck)
            {
                _nextControlModeCheck = Time.realtimeSinceStartup + 2.0f;
                EnforceControllerMode();
            }
        }

        // Tapa negra al arrancar: oculta los primeros fotogramas, que salen a medio dibujar
        private const float SegundosTapa = 3f;
        private float _tapaHasta = -1f;

        private bool _verFps;
        private float _fpsInicio;
        private int _fpsFotogramas;
        private int _fps;
        private GUIStyle _fpsStyle;
        private int _fpsStyleFontSize;
        private float _nextBarFix;
        private int _barChecksLeft = 2;
        private readonly Vector3[] _barCorners = new Vector3[4];
        private readonly HashSet<int> _barrasAjustadas = new HashSet<int>();

        private void Start()
        {
            _tapaHasta = Time.realtimeSinceStartup + SegundosTapa;
        }

        private void ActualizarFps()
        {
            _verFps = _cachedFpsCounter;
            if (!_verFps) return;
            float ahora = Time.realtimeSinceStartup;
            _fpsFotogramas++;
            if (ahora - _fpsInicio >= 0.5f)
            {
                _fps = Mathf.RoundToInt(_fpsFotogramas / (ahora - _fpsInicio));
                _fpsFotogramas = 0;
                _fpsInicio = ahora;
            }
        }

        private void OnGUI()
        {
            if (Event.current.type != EventType.Repaint) return;
            if (Time.realtimeSinceStartup < _tapaHasta)
            {
                GUI.depth = -1000;
                GUI.color = Color.black;
                GUI.DrawTexture(new Rect(0, 0, Screen.width, Screen.height), Texture2D.whiteTexture);
                GUI.color = Color.white;
                return;
            }
            if (!_verFps) return;
            int fontSize = Mathf.Max(14, Screen.height / 40);
            if (_fpsStyle == null || _fpsStyleFontSize != fontSize)
            {
                _fpsStyleFontSize = fontSize;
                _fpsStyle = new GUIStyle(GUI.skin.box) { fontSize = fontSize };
                _fpsStyle.normal.textColor = Color.white;
            }
            GUI.Box(new Rect(8, 8, fontSize * 6f, fontSize * 1.8f), _fps + " FPS", _fpsStyle);
        }

        // En pantallas 4:3 las barras pensadas para 16:9 se quedan flotando y dejan una raya
        // debajo: las barras anchas y bajas que acaban en ese borde se alargan hasta abajo.
        private void AjustarBarrasInferiores()
        {
            float ahora = Time.realtimeSinceStartup;
            if (ahora < _nextBarFix) return;
            if (_barChecksLeft > 0)
            {
                _barChecksLeft--;
                _nextBarFix = ahora + (_barChecksLeft > 0 ? 0.65f : 2.5f);
            }
            else
            {
                _nextBarFix = ahora + 2.5f;
            }
            if ((float)Screen.width / Mathf.Max(1, Screen.height) > 1.5f) return;
            if (_cachedAspectMode != 0) return;

            foreach (CanvasRenderer r in FindObjectsOfType<CanvasRenderer>())
            {
                var rt = r.transform as RectTransform;
                if (rt == null || _barrasAjustadas.Contains(rt.GetInstanceID())) continue;
                Canvas canvas = r.GetComponentInParent<Canvas>();
                if (canvas == null) continue;
                Canvas raiz = canvas.rootCanvas;
                if (raiz.renderMode == RenderMode.WorldSpace) continue;
                Camera cam = raiz.renderMode == RenderMode.ScreenSpaceOverlay ? null : raiz.worldCamera;

                rt.GetWorldCorners(_barCorners);
                Vector2 c0 = RectTransformUtility.WorldToScreenPoint(cam, _barCorners[0]);
                Vector2 c2 = RectTransformUtility.WorldToScreenPoint(cam, _barCorners[2]);
                float minX = Mathf.Min(c0.x, c2.x);
                float maxX = Mathf.Max(c0.x, c2.x);
                float minY = Mathf.Min(c0.y, c2.y);
                float maxY = Mathf.Max(c0.y, c2.y);
                float ancho = maxX - minX;
                float alto = maxY - minY;
                float hueco = minY / Screen.height;

                if (ancho < Screen.width * 0.95f || alto < Screen.height * 0.03f || alto > Screen.height * 0.22f) continue;
                if (hueco < 0.05f || hueco > 0.18f) continue;

                var parentRt = rt.parent as RectTransform;
                if (parentRt != null && string.Equals(parentRt.name, "Footer", StringComparison.OrdinalIgnoreCase))
                {
                    if (!_barrasAjustadas.Contains(parentRt.GetInstanceID()))
                    {
                        float unitsPerPx = Mathf.Abs(rt.rect.height * rt.localScale.y) / Mathf.Max(1f, alto);
                        parentRt.anchoredPosition -= new Vector2(0f, minY * unitsPerPx);
                        _barrasAjustadas.Add(parentRt.GetInstanceID());
                    }
                    _barrasAjustadas.Add(rt.GetInstanceID());
                }
                else
                {
                    float delta = minY * Mathf.Abs(rt.rect.height) / Mathf.Max(1f, alto);
                    if (c0.y <= c2.y)
                    {
                        rt.offsetMin -= new Vector2(0f, delta);
                    }
                    else
                    {
                        rt.offsetMax += new Vector2(0f, delta);
                    }
                    _barrasAjustadas.Add(rt.GetInstanceID());
                }
            }
        }

        private void LateUpdate()
        {
            if (_mainCam == null || !_mainCam.isActiveAndEnabled)
            {
                _mainCam = Camera.main;
            }
            AdjustCameraNearClipForGles(_mainCam);
            AjustarBarrasInferiores();
            ActualizarFps();
        }

#if UNITY_ANDROID && !UNITY_EDITOR
        private static bool _ctrlModeReflected;
        private static PropertyInfo _pmGlobalVarsProp;
        private static MethodInfo _pmFindFsmIntMethod;
        private static MethodInfo _pmFindFsmBoolMethod;
        private static FieldInfo _kocIsKeyboardField;
        private static AndroidJavaClass _juegoActivityCls;
        private static object _fsmCtrlConsole;
        private static object _fsmCtrlMode;
        private static object _fsmCombatBool;
        private static object _fsmSrBool;
        private static PropertyInfo _fsmIntValProp;
        private static PropertyInfo _fsmBoolValProp;
        private static bool _fsmVarsCached;
#endif
        private static bool _combatControlsClassic;
        private static bool _shootReloadSwapped;

        private static Dictionary<string, string> _cachedProps;
        private static bool _propsLoaded;
        private static string _propsPath;
        private static int _cachedTargetControlMode = -1;
        private static int _cachedAspectMode;
        private static bool _cachedFpsCounter;

        public static void InvalidateLauncherPropsCache()
        {
            _propsLoaded = false;
            _cachedProps = null;
            _cachedTargetControlMode = -1;
        }

        private static void RefreshCachedPrefs()
        {
            _cachedAspectMode = ReadLauncherInt("PC_AspectMode", 0);
            _cachedFpsCounter = ReadLauncherBool("PC_FpsCounter", false);
        }

        public static bool GetCombatControlsClassic() => _combatControlsClassic;
        public static bool GetShootReloadSwapped() => _shootReloadSwapped;

        /// <summary>Returns Crow Country Control Mode matching the device/user setting:
        /// 1 = PlayStation, 2 = Xbox, 4 = Nintendo (RG477M / Switch / Odin 2 NS).
        /// All values are &gt; 0 so EveryScenePrefab's Forced Console? check deactivates its override loop.</summary>
        public static int GetTargetControlMode()
        {
            if (_cachedTargetControlMode >= 0) return _cachedTargetControlMode;
#if UNITY_ANDROID && !UNITY_EDITOR
            int pref = ReadLauncherInt("PC_PadLayout", 0);
            if (pref == 1) { _cachedTargetControlMode = 2; return 2; } // Xbox
            if (pref == 2) { _cachedTargetControlMode = 4; return 4; } // Nintendo
            if (pref == 3) { _cachedTargetControlMode = 1; return 1; } // PlayStation
            try
            {
                if (_juegoActivityCls == null)
                {
                    _juegoActivityCls = new AndroidJavaClass("es.kbretro.paiscoronario.JuegoActivity");
                }
                int autoMode = _juegoActivityCls.GetStatic<int>("padLayoutAuto");
                if (autoMode == 0) { _cachedTargetControlMode = 1; return 1; }
                if (autoMode == 1 || autoMode == 2 || autoMode == 4)
                {
                    _cachedTargetControlMode = autoMode;
                    return autoMode;
                }
            }
            catch (Exception) { }
#endif
            _cachedTargetControlMode = 2; // Default Xbox ABXY
            return 2;
        }

        private static void SetCachedFsmIntIfNeeded(object fsmInt, int target)
        {
#if UNITY_ANDROID && !UNITY_EDITOR
            if (fsmInt == null || _fsmIntValProp == null) return;
            int cur = (int)_fsmIntValProp.GetValue(fsmInt, null);
            if (cur != target)
            {
                _fsmIntValProp.SetValue(fsmInt, target, null);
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
                        if (!_fsmVarsCached)
                        {
                            _fsmCtrlConsole = _pmFindFsmIntMethod.Invoke(globals, new object[] { "Control Mode Console" });
                            _fsmCtrlMode = _pmFindFsmIntMethod.Invoke(globals, new object[] { "Control Mode" });
                            if (_fsmCtrlConsole != null)
                                _fsmIntValProp = _fsmCtrlConsole.GetType().GetProperty("Value", BindingFlags.Public | BindingFlags.Instance);
                            else if (_fsmCtrlMode != null)
                                _fsmIntValProp = _fsmCtrlMode.GetType().GetProperty("Value", BindingFlags.Public | BindingFlags.Instance);

                            if (_pmFindFsmBoolMethod != null)
                            {
                                _fsmCombatBool = _pmFindFsmBoolMethod.Invoke(globals, new object[] { "SETTINGSCombatControls" });
                                _fsmSrBool = _pmFindFsmBoolMethod.Invoke(globals, new object[] { "SETTINGSShootReload" });
                                if (_fsmCombatBool != null)
                                    _fsmBoolValProp = _fsmCombatBool.GetType().GetProperty("Value", BindingFlags.Public | BindingFlags.Instance);
                                else if (_fsmSrBool != null)
                                    _fsmBoolValProp = _fsmSrBool.GetType().GetProperty("Value", BindingFlags.Public | BindingFlags.Instance);
                            }
                            if (_fsmCtrlConsole != null || _fsmCtrlMode != null)
                            {
                                _fsmVarsCached = true;
                            }
                        }

                        int target = GetTargetControlMode();
                        // Write Control Mode Console (> 0) first so EveryScenePrefab's Forced Console?
                        // transitions to Set to Forced -> Deactivate instead of resetting Control Mode to Xbox (2).
                        SetCachedFsmIntIfNeeded(_fsmCtrlConsole, target);
                        SetCachedFsmIntIfNeeded(_fsmCtrlMode, target);

                        if (_fsmBoolValProp != null)
                        {
                            if (_fsmCombatBool != null) _combatControlsClassic = (bool)_fsmBoolValProp.GetValue(_fsmCombatBool, null);
                            if (_fsmSrBool != null) _shootReloadSwapped = (bool)_fsmBoolValProp.GetValue(_fsmSrBool, null);
                        }
                    }
                }
            }
            catch (Exception) { }
#endif
        }

        private static readonly string[] I2LanguageNames =
        {
            "English",
            "French",
            "German",
            "Spanish",
            "Portuguese (Brazil)",
            "Italian",
            "Japanese",
            "Korean",
            "Chinese (Simplified)",
            "Chinese (Traditional)"
        };
#if UNITY_ANDROID && !UNITY_EDITOR
        private static bool _i2LocChecked;
        private static PropertyInfo _i2CurrentLangProp;
        private static MethodInfo _i2LocalizeAllMethod;
        private static object _fsmLangInt;
        private static int _lastAppliedLangIdx = -1;
#endif

        public static void ApplyLauncherLanguage(bool forceLocalizeAll)
        {
#if UNITY_ANDROID && !UNITY_EDITOR
            try
            {
                int langIdx = ReadLauncherInt("PC_LanguageResolved", -1);
                if (langIdx < 0 || langIdx >= I2LanguageNames.Length) return;
                string targetLang = I2LanguageNames[langIdx];

                if (PlayerPrefs.GetString("I2 Language", "") != targetLang)
                {
                    PlayerPrefs.SetString("I2 Language", targetLang);
                    PlayerPrefs.Save();
                }

                if (!_i2LocChecked)
                {
                    _i2LocChecked = true;
                    Type lmType = FindRuntimeType("I2.Loc.LocalizationManager");
                    if (lmType != null)
                    {
                        _i2CurrentLangProp = lmType.GetProperty("CurrentLanguage", BindingFlags.Public | BindingFlags.Static);
                        _i2LocalizeAllMethod = lmType.GetMethod("LocalizeAll", BindingFlags.Public | BindingFlags.Static, null, new[] { typeof(bool) }, null);
                    }
                }

                if (_i2CurrentLangProp != null)
                {
                    string cur = _i2CurrentLangProp.GetValue(null, null) as string;
                    if (!string.Equals(cur, targetLang, StringComparison.Ordinal) || forceLocalizeAll || _lastAppliedLangIdx != langIdx)
                    {
                        _i2CurrentLangProp.SetValue(null, targetLang, null);
                        if (_i2LocalizeAllMethod != null)
                        {
                            _i2LocalizeAllMethod.Invoke(null, new object[] { true });
                        }
                        _lastAppliedLangIdx = langIdx;
                    }
                }

                // Mantener sincronizada la variable global SETTINGSLanguageInt de PlayMaker (menú Opciones del juego)
                if (_pmGlobalVarsProp != null && _pmFindFsmIntMethod != null)
                {
                    object globals = _pmGlobalVarsProp.GetValue(null, null);
                    if (globals != null)
                    {
                        if (_fsmLangInt == null)
                        {
                            _fsmLangInt = _pmFindFsmIntMethod.Invoke(globals, new object[] { "SETTINGSLanguageInt" });
                            if (_fsmLangInt != null && _fsmIntValProp == null)
                            {
                                _fsmIntValProp = _fsmLangInt.GetType().GetProperty("Value", BindingFlags.Public | BindingFlags.Instance);
                            }
                        }
                        SetCachedFsmIntIfNeeded(_fsmLangInt, langIdx);
                    }
                }
            }
            catch (Exception) { }
#endif
        }

        public void ReloadLauncherPrefs(string _)
        {
            InvalidateLauncherPropsCache();
            RefreshCachedPrefs();
            ApplyLauncherLanguage(true);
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
            if (_propsLoaded) return _cachedProps;
#if UNITY_ANDROID && !UNITY_EDITOR
            try
            {
                if (string.IsNullOrEmpty(_propsPath))
                {
                    using (var unityPlayer = new AndroidJavaClass("com.unity3d.player.UnityPlayer"))
                    using (var activity = unityPlayer.GetStatic<AndroidJavaObject>("currentActivity"))
                    using (var filesDir = activity.Call<AndroidJavaObject>("getFilesDir"))
                    {
                        _propsPath = Path.Combine(filesDir.Call<string>("getAbsolutePath"), "pais_coronario_prefs.properties");
                    }
                }
                if (!string.IsNullOrEmpty(_propsPath) && File.Exists(_propsPath))
                {
                    var dict = new Dictionary<string, string>(StringComparer.Ordinal);
                    string[] lines = File.ReadAllLines(_propsPath);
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
                    _cachedProps = dict;
                    _propsLoaded = true;
                    return dict;
                }
            }
            catch (Exception) { }
#endif
            _propsLoaded = true;
            _cachedProps = null;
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
        private static readonly Dictionary<int, float> _origNear = new Dictionary<int, float>();

        private static void AdjustCameraNearClipForGles(Camera c)
        {
            if (c == null || c.orthographic) return;
            int cid = c.GetInstanceID();
            if (!_origNear.TryGetValue(cid, out float origNear))
            {
                origNear = c.nearClipPlane;
                _origNear[cid] = origNear;
            }
            // GLES3 tiene poca precisión de profundidad lejos de la cámara: acercar el plano
            // near a la escena es lo que más reduce el z-fighting de paredes casi coplanares.
            float near = origNear;
            if (c.transform.parent != null)
            {
                float localDist = Mathf.Abs(c.transform.localPosition.z);
                if (localDist > 30f) near = Mathf.Max(near, Mathf.Min(150f, localDist * 0.4f));
            }
            if (c.fieldOfView < 15f && c.farClipPlane >= 500f) near = Mathf.Max(near, 10f);
            // Cámara de salas (fov ~13, near 0.1, far 24): subir near multiplica la precisión (1.5f en planos cortos <=40 para no recortar)
            else if (!c.orthographic && c.fieldOfView < 15f) near = Mathf.Max(near, c.farClipPlane <= 40f ? 1.5f : 3f);
            c.nearClipPlane = near;

            // Si el juego dibuja en una textura con profundidad de 16 bits, subirla a 24
            RenderTexture rt = c.targetTexture;
            if (rt != null && rt.depth > 0 && rt.depth < 24)
            {
                Debug.Log("[PaisCoronario] RT " + rt.name + " profundidad " + rt.depth + " -> 24");
                rt.Release();
                rt.depth = 24;
                rt.Create();
            }
        }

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
                AdjustCameraNearClipForGles(c);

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

        // ------------------------------------------------------------------
        // Quick Resume & Quick Menu Save/Load (zero compile-time dependency on Assembly-CSharp)
        // ------------------------------------------------------------------
        private static int _pendingRestoreSlot = -1;
        private static string _pendingRestoreScene = "";
        private static object _cachedFilterAsset;

        private static Type FindRuntimeType(string fullName)
        {
            foreach (Assembly asm in AppDomain.CurrentDomain.GetAssemblies())
            {
                Type t = asm.GetType(fullName);
                if (t != null) return t;
            }
            return null;
        }

        private static void ShowInGameNotice(string msg)
        {
#if UNITY_ANDROID && !UNITY_EDITOR
            try
            {
                if (_juegoActivityCls == null)
                {
                    _juegoActivityCls = new AndroidJavaClass("es.kbretro.paiscoronario.JuegoActivity");
                }
                _juegoActivityCls.CallStatic("mostrarAvisoEnJuego", msg);
            }
            catch (Exception) { }
#endif
        }

        public static bool ConsumeQuickResume()
        {
#if UNITY_ANDROID && !UNITY_EDITOR
            try
            {
                if (_juegoActivityCls == null)
                {
                    _juegoActivityCls = new AndroidJavaClass("es.kbretro.paiscoronario.JuegoActivity");
                }
                bool wanted = _juegoActivityCls.CallStatic<bool>("consumirInicioRapido");
                if (!wanted) return false;
                string savesDir = Path.Combine(Application.persistentDataPath, "Saves");
                for (int s = 1; s <= 4; s++)
                {
                    string p = Path.Combine(savesDir, "save" + s + ".sav");
                    if (File.Exists(p) && new FileInfo(p).Length > 0)
                    {
                        return true;
                    }
                }
            }
            catch (Exception) { }
#endif
            return false;
        }

        private static void CacheGameplayFilterFromAssets()
        {
            try
            {
                Type saveType = FindRuntimeType("com.sfbgames.playmaker.CrowCountrySave");
                FieldInfo cachedField = saveType?.GetField("cachedGameplayFilter", BindingFlags.Public | BindingFlags.Static);
                if (cachedField != null && cachedField.GetValue(null) != null)
                {
                    _cachedFilterAsset = cachedField.GetValue(null);
                    return;
                }
                if (_cachedFilterAsset == null)
                {
                    Type filterType = FindRuntimeType("com.sfbgames.playmaker.PMGlobalVarFilter");
                    if (filterType != null)
                    {
                        UnityEngine.Object[] objs = Resources.FindObjectsOfTypeAll(filterType);
                        for (int i = 0; i < objs.Length; i++)
                        {
                            if (objs[i] != null && objs[i].name == "SaveFilterProgress")
                            {
                                _cachedFilterAsset = objs[i];
                                break;
                            }
                        }
                    }
                }
                if (cachedField != null && _cachedFilterAsset != null)
                {
                    cachedField.SetValue(null, _cachedFilterAsset);
                }
            }
            catch (Exception) { }
        }

        private static object GetGameplayFilter()
        {
            CacheGameplayFilterFromAssets();
            return _cachedFilterAsset;
        }

        private static string NiceRoomLabel(string scenePath)
        {
            if (string.IsNullOrEmpty(scenePath)) return "Crow Country";
            string n = scenePath.Replace('\\', '/');
            int slash = n.LastIndexOf('/');
            if (slash >= 0) n = n.Substring(slash + 1);
            if (n.EndsWith(".unity", StringComparison.OrdinalIgnoreCase)) n = n.Substring(0, n.Length - 6);
            return string.IsNullOrEmpty(n) ? "Crow Country" : n;
        }

        private static string GetSlotDisplayLabel(int slot)
        {
            return slot == 4 ? "Guardado rápido" : ("Ranura " + slot);
        }

        private static object GetMaraInstance()
        {
            try
            {
                Type mlType = FindRuntimeType("Code.com.sfbgames.crowcountry.MaraLoader");
                FieldInfo fi = mlType?.GetField("_maraInstance", BindingFlags.NonPublic | BindingFlags.Static);
                if (fi != null)
                {
                    object inst = fi.GetValue(null);
                    if (inst != null) return inst;
                }
                Type ccType = FindRuntimeType("Code.com.sfbgames.crowcountry.CharacterAndCamera");
                if (ccType != null)
                {
                    return FindObjectOfType(ccType, true);
                }
            }
            catch (Exception) { }
            return null;
        }

        private static void WriteSidecarPos(int slot, string sceneName)
        {
            try
            {
                object mara = GetMaraInstance();
                if (mara == null) return;
                Type ccType = mara.GetType();
                var charGo = ccType.GetField("character", BindingFlags.Public | BindingFlags.Instance)?.GetValue(mara) as GameObject;
                var camGo = ccType.GetField("camera", BindingFlags.Public | BindingFlags.Instance)?.GetValue(mara) as GameObject;
                if (charGo == null || camGo == null) return;
                Vector3 cp = charGo.transform.localPosition;
                float cy = charGo.transform.localRotation.eulerAngles.y;
                Vector3 kp = camGo.transform.localPosition;
                float ky = camGo.transform.localRotation.eulerAngles.y;
                string savesDir = Path.Combine(Application.persistentDataPath, "Saves");
                if (!Directory.Exists(savesDir)) Directory.CreateDirectory(savesDir);
                string posPath = Path.Combine(savesDir, "save" + slot + ".pos");
                string line = string.Format(
                    CultureInfo.InvariantCulture,
                    "{0}|{1:F4},{2:F4},{3:F4}|{4:F3}|{5:F4},{6:F4},{7:F4}|{8:F3}",
                    sceneName ?? "", cp.x, cp.y, cp.z, cy, kp.x, kp.y, kp.z, ky);
                File.WriteAllText(posPath, line);
            }
            catch (Exception) { }
        }

        public static void RefreshSaveSlotsMeta()
        {
            try
            {
                Type saveType = FindRuntimeType("com.sfbgames.playmaker.CrowCountrySave");
                MethodInfo loadSlot = saveType?.GetMethod("LoadFromSlot", BindingFlags.Public | BindingFlags.Static);
                if (loadSlot == null) return;

                string savesDir = Path.Combine(Application.persistentDataPath, "Saves");
                if (!Directory.Exists(savesDir)) Directory.CreateDirectory(savesDir);

                long latestTime = long.MinValue;
                int latestSlot = -1;
                string latestName = "";
                var sb = new System.Text.StringBuilder();

                for (int s = 1; s <= 4; s++)
                {
                    object slotObj = loadSlot.Invoke(null, new object[] { s, false });
                    if (slotObj == null) continue;
                    Type st = slotObj.GetType();
                    string scene = st.GetField("lastSavePointScene", BindingFlags.Public | BindingFlags.Instance)?.GetValue(slotObj) as string ?? "";
                    string point = st.GetField("lastSavePointName", BindingFlags.Public | BindingFlags.Instance)?.GetValue(slotObj) as string ?? "";
                    long ft = 0L;
                    object ftObj = st.GetField("lastSaveTime", BindingFlags.Public | BindingFlags.Instance)?.GetValue(slotObj);
                    if (ftObj != null) ft = Convert.ToInt64(ftObj);

                    string room = !string.IsNullOrEmpty(point) && point != "LOUNGE" ? point : NiceRoomLabel(scene);
                    string dateStr = "";
                    try
                    {
                        if (ft > 0) dateStr = DateTime.FromFileTimeUtc(ft).ToLocalTime().ToString("dd/MM HH:mm", CultureInfo.InvariantCulture);
                    }
                    catch (Exception) { }
                    string cleanRoom = room.Replace('\n', ' ').Replace('\r', ' ');
                    sb.Append("slot.").Append(s).Append(".room=").Append(cleanRoom).Append('\n');
                    sb.Append("slot.").Append(s).Append(".date=").Append(dateStr).Append('\n');
                    sb.Append("slot.").Append(s).Append(".time=").Append(ft).Append('\n');
                    if (ft >= latestTime)
                    {
                        latestTime = ft;
                        latestSlot = s;
                        latestName = cleanRoom;
                    }
                }
                if (latestSlot > 0)
                {
                    sb.Append("latest.slot=").Append(latestSlot).Append('\n');
                    sb.Append("latest.name=").Append(latestName).Append('\n');
                }
                string dst = Path.Combine(savesDir, "slots_meta.properties");
                string tmp = dst + ".tmp";
                File.WriteAllText(tmp, sb.ToString());
                if (File.Exists(dst)) File.Delete(dst);
                File.Move(tmp, dst);
            }
            catch (Exception) { }
        }

        public static void NotifySlotLoadedFromGame(int slotId, string scenePath)
        {
            _pendingRestoreSlot = slotId;
            _pendingRestoreScene = scenePath ?? "";
        }

        private void CheckPendingSidecarRestore(Scene scene)
        {
            if (_pendingRestoreSlot < 1 || _pendingRestoreSlot > 4) return;
            string activeName = scene.name ?? "";
            string activePath = scene.path ?? "";
            if (activeName.Equals("Logos", StringComparison.OrdinalIgnoreCase)
                || activeName.Equals("Title", StringComparison.OrdinalIgnoreCase)
                || activeName.Equals("Boot", StringComparison.OrdinalIgnoreCase))
            {
                return;
            }
            if (!string.IsNullOrEmpty(_pendingRestoreScene))
            {
                string wantLeaf = NiceRoomLabel(_pendingRestoreScene);
                if (!string.IsNullOrEmpty(activeName) && !activeName.Equals(wantLeaf, StringComparison.OrdinalIgnoreCase)
                    && activePath.IndexOf(wantLeaf, StringComparison.OrdinalIgnoreCase) < 0)
                {
                    return;
                }
            }
            int slot = _pendingRestoreSlot;
            _pendingRestoreSlot = -1;
            _pendingRestoreScene = "";
            StartCoroutine(RestoreSidecarRoutine(slot));
        }

        private IEnumerator RestoreSidecarRoutine(int slot)
        {
            yield return null;
            yield return null;
            try
            {
                string posPath = Path.Combine(Application.persistentDataPath, "Saves", "save" + slot + ".pos");
                if (!File.Exists(posPath)) yield break;
                string raw = File.ReadAllText(posPath).Trim();
                string[] parts = raw.Split('|');
                if (parts.Length < 5) yield break;
                string[] cpStr = parts[1].Split(',');
                string[] kpStr = parts[3].Split(',');
                if (cpStr.Length < 3 || kpStr.Length < 3) yield break;
                Vector3 cp = new Vector3(
                    float.Parse(cpStr[0], CultureInfo.InvariantCulture),
                    float.Parse(cpStr[1], CultureInfo.InvariantCulture),
                    float.Parse(cpStr[2], CultureInfo.InvariantCulture));
                float cy = float.Parse(parts[2], CultureInfo.InvariantCulture);
                Vector3 kp = new Vector3(
                    float.Parse(kpStr[0], CultureInfo.InvariantCulture),
                    float.Parse(kpStr[1], CultureInfo.InvariantCulture),
                    float.Parse(kpStr[2], CultureInfo.InvariantCulture));
                float ky = float.Parse(parts[4], CultureInfo.InvariantCulture);

                object mara = GetMaraInstance();
                if (mara == null) yield break;
                Type ccType = mara.GetType();
                var charGo = ccType.GetField("character", BindingFlags.Public | BindingFlags.Instance)?.GetValue(mara) as GameObject;
                var camGo = ccType.GetField("camera", BindingFlags.Public | BindingFlags.Instance)?.GetValue(mara) as GameObject;
                var rotGo = ccType.GetField("cameraRotateMe", BindingFlags.Public | BindingFlags.Instance)?.GetValue(mara) as GameObject;
                if (charGo != null)
                {
                    charGo.transform.localPosition = cp;
                    charGo.transform.localRotation = Quaternion.Euler(0f, cy, 0f);
                }
                if (camGo != null)
                {
                    camGo.transform.localPosition = kp;
                    camGo.transform.localRotation = Quaternion.Euler(0f, ky, 0f);
                }
                if (rotGo != null)
                {
                    rotGo.transform.localRotation = Quaternion.identity;
                }
            }
            catch (Exception) { }
        }

        public void QuickSaveSlot(string slotStr)
        {
            if (!int.TryParse(slotStr, out int slot) || slot < 1 || slot > 4) slot = 4;
            Scene sc = SceneManager.GetActiveScene();
            string sName = sc.name ?? "";
            if (sName.Equals("Logos", StringComparison.OrdinalIgnoreCase)
                || sName.Equals("Title", StringComparison.OrdinalIgnoreCase)
                || sName.Equals("Boot", StringComparison.OrdinalIgnoreCase)
                || sName.Equals("Ending", StringComparison.OrdinalIgnoreCase))
            {
                ShowInGameNotice("⚠ Entra en una partida antes de guardar.");
                return;
            }
            try
            {
                Type saveType = FindRuntimeType("com.sfbgames.playmaker.CrowCountrySave");
                MethodInfo gtb = saveType?.GetMethod("GlobalsToBytes", BindingFlags.Public | BindingFlags.Static);
                MethodInfo sts = saveType?.GetMethod("SaveToSlot", BindingFlags.Public | BindingFlags.Static);
                if (gtb == null || sts == null)
                {
                    ShowInGameNotice("⚠ No se pudo acceder al sistema de guardado.");
                    return;
                }
                object filter = GetGameplayFilter();
                byte[] bytes = gtb.Invoke(null, new[] { filter }) as byte[];
                if (bytes == null || bytes.Length == 0)
                {
                    ShowInGameNotice("⚠ Error al serializar el estado.");
                    return;
                }
                string scenePath = sc.path ?? "";
                if (scenePath.StartsWith("Assets/", StringComparison.OrdinalIgnoreCase))
                    scenePath = scenePath.Substring(7);
                if (scenePath.EndsWith(".unity", StringComparison.OrdinalIgnoreCase))
                    scenePath = scenePath.Substring(0, scenePath.Length - 6);
                string roomLabel = NiceRoomLabel(scenePath);
                bool ok = (bool)sts.Invoke(null, new object[] { slot, bytes, scenePath, roomLabel, false });
                if (ok)
                {
                    WriteSidecarPos(slot, scenePath);
                    RefreshSaveSlotsMeta();
                    ShowInGameNotice("💾 Guardado en " + GetSlotDisplayLabel(slot) + " (" + roomLabel + ")");
                }
                else
                {
                    ShowInGameNotice("⚠ No se pudo escribir la partida.");
                }
            }
            catch (Exception)
            {
                ShowInGameNotice("⚠ Error al guardar la partida.");
            }
        }

        public void QuickLoadSlot(string slotStr)
        {
            if (!int.TryParse(slotStr, out int slot) || slot < 1 || slot > 4) slot = 4;
            try
            {
                Type saveType = FindRuntimeType("com.sfbgames.playmaker.CrowCountrySave");
                MethodInfo lfs = saveType?.GetMethod("LoadFromSlot", BindingFlags.Public | BindingFlags.Static);
                MethodInfo btg = saveType?.GetMethod("BytesToGlobals", BindingFlags.Public | BindingFlags.Static);
                if (lfs == null || btg == null)
                {
                    ShowInGameNotice("⚠ No se pudo acceder al sistema de carga.");
                    return;
                }
                object slotObj = lfs.Invoke(null, new object[] { slot, true });
                if (slotObj == null)
                {
                    ShowInGameNotice("⚠ " + GetSlotDisplayLabel(slot) + " está vacío.");
                    return;
                }
                Type st = slotObj.GetType();
                byte[] bytes = st.GetField("globalVarsBytes", BindingFlags.Public | BindingFlags.Instance)?.GetValue(slotObj) as byte[];
                string scenePath = st.GetField("lastSavePointScene", BindingFlags.Public | BindingFlags.Instance)?.GetValue(slotObj) as string ?? "";
                if (bytes == null || bytes.Length == 0 || string.IsNullOrEmpty(scenePath))
                {
                    ShowInGameNotice("⚠ Partida dañada o vacía.");
                    return;
                }
                object filter = GetGameplayFilter();
                btg.Invoke(null, new object[] { bytes, true, filter });
                _pendingRestoreSlot = slot;
                _pendingRestoreScene = scenePath;
                string loadTarget = scenePath;
                if (loadTarget.StartsWith("Assets/", StringComparison.OrdinalIgnoreCase))
                    loadTarget = loadTarget.Substring(7);
                if (loadTarget.EndsWith(".unity", StringComparison.OrdinalIgnoreCase))
                    loadTarget = loadTarget.Substring(0, loadTarget.Length - 6);
                string leaf = NiceRoomLabel(loadTarget);
                ShowInGameNotice("📂 Cargando " + GetSlotDisplayLabel(slot) + "...");
                if (Application.CanStreamedLevelBeLoaded(loadTarget))
                    SceneManager.LoadScene(loadTarget);
                else
                    SceneManager.LoadScene(leaf);
            }
            catch (Exception)
            {
                ShowInGameNotice("⚠ Error al cargar la partida.");
            }
        }
    }
}
