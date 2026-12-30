using System;
using System.Collections.Generic;
using System.Reflection;
using UnityEngine;

namespace PaisCoronario.AndroidPort
{
    /// <summary>
    /// Zero-reflection input bridge read directly by patched PlayMaker input actions every frame.
    /// Merges Android physical gamepads (RG477M, Odin 2 Portal, Xbox/PS/generic), Unity Joystick fallback,
    /// and on-screen touch controls independently of Rewired.
    /// </summary>
    public static class AndroidInputBridge
    {
        private static readonly string[] ButtonNames =
        {
            "Up Button", "Down Button", "Left Button", "Right Button",
            "Start Button", "Middle Button", "R Button", "L Button",
            "R2 Button", "L2 Button", "L3", "R3",
            "Combat Shoot", "Combat Raise", "Combat Reload"
        };

        private static readonly string[] AxisNames =
        {
            "LX", "LY", "RX", "RY", "DPAD X", "DPAD Y"
        };

        private static readonly bool[] _currButtons = new bool[ButtonNames.Length];
        private static readonly bool[] _prevButtons = new bool[ButtonNames.Length];
        private static readonly float[] _currAxes = new float[AxisNames.Length];
        private static readonly float[] _prevAxes = new float[AxisNames.Length];
        private static readonly Dictionary<string, int> _buttonIndex = BuildIndex(ButtonNames);
        private static readonly Dictionary<string, int> _axisIndex = BuildIndex(AxisNames);

        public static bool AnyButtonDown { get; private set; }
        public static bool PreferAndroidPad { get; set; }

        private static Dictionary<string, int> BuildIndex(string[] names)
        {
            var dict = new Dictionary<string, int>(names.Length, StringComparer.OrdinalIgnoreCase);
            for (int i = 0; i < names.Length; i++) dict[names[i]] = i;
            return dict;
        }

        public static void UpdateFrame(bool[] buttons, float[] axes)
        {
            bool anyDown = false;
            for (int i = 0; i < _currButtons.Length; i++)
            {
                _prevButtons[i] = _currButtons[i];
                bool next = buttons != null && i < buttons.Length && buttons[i];
                _currButtons[i] = next;
                if (next && !_prevButtons[i]) anyDown = true;
            }
            for (int i = 0; i < _currAxes.Length; i++)
            {
                _prevAxes[i] = _currAxes[i];
                float next = (axes != null && i < axes.Length) ? Mathf.Clamp(axes[i], -1f, 1f) : 0f;
                _currAxes[i] = next;
                if (Mathf.Abs(next) >= 0.5f && Mathf.Abs(_prevAxes[i]) < 0.5f) anyDown = true;
            }
            AnyButtonDown = anyDown;
        }

        public static bool GetButton(string actionName, bool rewiredValue)
        {
            if (!string.IsNullOrEmpty(actionName) && _buttonIndex.TryGetValue(actionName, out int idx))
            {
                if (PreferAndroidPad) return _currButtons[idx];
                return rewiredValue || _currButtons[idx];
            }
            return rewiredValue;
        }

        public static bool GetButtonDown(string actionName, bool rewiredValue)
        {
            if (!string.IsNullOrEmpty(actionName) && _buttonIndex.TryGetValue(actionName, out int idx))
            {
                bool local = _currButtons[idx] && !_prevButtons[idx];
                if (PreferAndroidPad) return local;
                return rewiredValue || local;
            }
            return rewiredValue;
        }

        public static bool GetButtonUp(string actionName, bool rewiredValue)
        {
            if (!string.IsNullOrEmpty(actionName) && _buttonIndex.TryGetValue(actionName, out int idx))
            {
                bool local = !_currButtons[idx] && _prevButtons[idx];
                if (PreferAndroidPad) return local;
                return rewiredValue || local;
            }
            return rewiredValue;
        }

        public static float GetAxis(string actionName, float rewiredValue)
        {
            if (!string.IsNullOrEmpty(actionName) && _axisIndex.TryGetValue(actionName, out int idx))
            {
                float local = _currAxes[idx];
                if (PreferAndroidPad) return local;
                if (Mathf.Abs(local) >= Mathf.Abs(rewiredValue)) return local;
            }
            return rewiredValue;
        }

        public static float GetAxisRaw(string actionName, float rewiredValue)
        {
            return GetAxis(actionName, rewiredValue);
        }
    }

    /// <summary>
    /// Universal Android vibration bridge (gamepads + internal handheld motors like RG477M / Odin 2).
    /// Respects the PC_Vibrate launcher/quick-menu toggle inside JuegoActivity.
    /// </summary>
    public static class AndroidHaptics
    {
#if UNITY_ANDROID && !UNITY_EDITOR
        private static AndroidJavaClass _juegoCls;
        private static bool _initFailed;

        private static void Ensure()
        {
            if (_juegoCls != null || _initFailed) return;
            try
            {
                _juegoCls = new AndroidJavaClass("es.kbretro.paiscoronario.JuegoActivity");
            }
            catch (Exception)
            {
                _initFailed = true;
            }
        }
#endif

        public static void Vibrate(float intensity, float durationSeconds, int motorIndex = 0)
        {
#if UNITY_ANDROID && !UNITY_EDITOR
            Ensure();
            if (_juegoCls == null) return;
            try
            {
                _juegoCls.CallStatic("vibrar", intensity, durationSeconds, motorIndex);
            }
            catch (Exception) { }
#endif
        }

        public static void Stop()
        {
#if UNITY_ANDROID && !UNITY_EDITOR
            Ensure();
            if (_juegoCls == null) return;
            try
            {
                _juegoCls.CallStatic("detenerVibracion");
            }
            catch (Exception) { }
#endif
        }
    }

    [DefaultExecutionOrder(-1000)]
    public class CrowCountryTouchControls : MonoBehaviour
    {
        public enum TouchVisibilityMode { Auto = 0, Always = 1, Off = 2 }

        private const string CustomControllerTag = "AndroidPad";
        private const float StickDeadzone = 0.15f;
        private const float PhysicalStickDeadzone = 0.22f;

        // Bitmask matching JuegoActivity.java
        private const int BIT_A = 1 << 0;
        private const int BIT_B = 1 << 1;
        private const int BIT_X = 1 << 2;
        private const int BIT_Y = 1 << 3;
        private const int BIT_L1 = 1 << 4;
        private const int BIT_R1 = 1 << 5;
        private const int BIT_L2 = 1 << 6;
        private const int BIT_R2 = 1 << 7;
        private const int BIT_START = 1 << 8;
        private const int BIT_SELECT = 1 << 9;
        private const int BIT_L3 = 1 << 10;
        private const int BIT_R3 = 1 << 11;
        private const int BIT_DPAD_UP = 1 << 12;
        private const int BIT_DPAD_DOWN = 1 << 13;
        private const int BIT_DPAD_LEFT = 1 << 14;
        private const int BIT_DPAD_RIGHT = 1 << 15;

        private TouchVisibilityMode _mode = TouchVisibilityMode.Auto;
        private bool _touchVisible = true;
        private bool _hasPhysicalGamepad;
        private float _nextJoystickPollTime;

        // Left virtual stick state
        private int _stickFingerId = -1;
        private Vector2 _stickCenter;
        private Vector2 _stickValue;

        // Horizontal drag camera rotation (anywhere on empty screen space)
        private int _camFingerId = -1;
        private float _camLastX;
        private float _touchCamRX;
        private float _touchCamSmoothRX;

        // Aim toggle: un toque activa, otro desactiva
        private bool _aimToggle;
        private bool _aimWasDown;

        private struct TouchBtn
        {
            public string Id;
            public string AssignedKey;
            public string Label;
            public string XboxLabel;
            public Color XboxColor;
            public int ActionId;
            public int SecondaryActionId;
            public Vector2 NormPos;
            public float RadiusFrac;
            public float WidthFrac;    // > 0 for rectangular wide split plates
            public float HeightFrac;
            public bool IsQuickMenu;   // Triggers JuegoActivity.abrirMenuDesdeUnity() on tap
            public bool HideIfIcon;
            public string IconName;
            public Texture2D IconTex;
            public int PlateHalf;      // -1 = full/circle, 0 = left half of wide plate, 1 = right half
            public bool Held;
            public bool WasHeld;
            public int FingerId;
        }

        private TouchBtn[] _buttons;
        private Vector2 _stickNormPos = new Vector2(0.135f, 0.745f);
        private float _stickRadiusFrac = 0.125f;
        private float _touchScale = 1.0f;
        private int _touchStyle; // 0 = Crow Country, 1 = Xbox
        private int _lastLayoutW = -1;
        private int _lastLayoutH = -1;
        private int _lastSceneHandle = -1;

        private Texture2D _circleTex;
        private Texture2D _pillTex;
        private Texture2D _stickBaseTex;
        private Texture2D _stickKnobTex;
        private Texture2D _mapInvPlateTex;
        private Texture2D _pausePlateTex;
        private Texture2D _interactTex;
        private Texture2D _runTex;
        private Texture2D _reloadTex;
        private Texture2D _ammoReloadTex;
        private Texture2D _shootTex;
        private Texture2D _lanternTex;
        private Texture2D _xboxCircleBgTex;
        private Texture2D _xboxCircleRingTex;
        private Texture2D _xboxPillBgTex;
        private Texture2D _xboxStickBaseTex;
        private Texture2D _xboxStickKnobTex;
        private bool _iconsLoaded;
        private GUIStyle _labelStyle;
        private GUIStyle _xboxLabelStyle;
        private GUIStyle _xboxPillLabelStyle;

        // Rewired reflection bridge (works cleanly even in Boot-only UnityProject without Rewired_Core.dll)
        private Type _reInputType;
        private PropertyInfo _isReadyProp;
        private PropertyInfo _playersProp;
        private EventInfo _inputUpdateEvent;
        private Delegate _inputUpdateHandler;
        private bool _rewiredSubscribed;
        private object _customController;
        private MethodInfo _setAxisValueMethod;
        private MethodInfo _setButtonValueMethod;
        private Action<int, float> _setAxisVoid;
        private Func<int, float, bool> _setAxisBool;
        private Action<int, bool> _setButtonVoid;
        private Func<int, bool, bool> _setButtonBool;
        private readonly object[] _invokeArgs2 = new object[2];
        private bool[] _btnSeen;

#if UNITY_ANDROID && !UNITY_EDITOR
        private AndroidJavaClass _juegoActivityClass;
        private IntPtr _clsGlobalRef = IntPtr.Zero;
        private IntPtr _fidPadActivo = IntPtr.Zero;
        private IntPtr _fidPadButtons = IntPtr.Zero;
        private IntPtr _midConsumeLatch = IntPtr.Zero;
        private IntPtr _fidPadLX = IntPtr.Zero;
        private IntPtr _fidPadLY = IntPtr.Zero;
        private IntPtr _fidPadRX = IntPtr.Zero;
        private IntPtr _fidPadRY = IntPtr.Zero;
        private IntPtr _fidPadHatX = IntPtr.Zero;
        private IntPtr _fidPadHatY = IntPtr.Zero;
        private IntPtr _fidPadL2 = IntPtr.Zero;
        private IntPtr _fidPadR2 = IntPtr.Zero;
        private bool _jniRawReady;
        private static readonly jvalue[] EmptyJValues = new jvalue[0];
#endif

        public Vector2 StickValue => _stickValue;

        private void Awake()
        {
            useGUILayout = false;
            RefreshPrefs();
            InitJavaBridge();
            InitButtons();
            ApplyLayoutForAspect(Screen.width, Screen.height);
            InitRewiredTypes();
            RefreshGamepadPresence();
        }

        private void OnEnable()
        {
            TrySubscribeRewired();
        }

        private void OnDisable()
        {
            UnsubscribeRewired();
        }

        private void OnDestroy()
        {
            UnsubscribeRewired();
            DestroyTex(ref _circleTex);
            DestroyTex(ref _pillTex);
            DestroyTex(ref _stickBaseTex);
            DestroyTex(ref _stickKnobTex);
            DestroyTex(ref _mapInvPlateTex);
            DestroyTex(ref _pausePlateTex);
            DestroyTex(ref _interactTex);
            DestroyTex(ref _runTex);
            DestroyTex(ref _reloadTex);
            DestroyTex(ref _ammoReloadTex);
            DestroyTex(ref _shootTex);
            DestroyTex(ref _lanternTex);
            DestroyTex(ref _xboxCircleBgTex);
            DestroyTex(ref _xboxCircleRingTex);
            DestroyTex(ref _xboxPillBgTex);
            DestroyTex(ref _xboxStickBaseTex);
            DestroyTex(ref _xboxStickKnobTex);
#if UNITY_ANDROID && !UNITY_EDITOR
            if (_clsGlobalRef != IntPtr.Zero)
            {
                AndroidJNI.DeleteGlobalRef(_clsGlobalRef);
                _clsGlobalRef = IntPtr.Zero;
            }
            _jniRawReady = false;
            if (_juegoActivityClass != null)
            {
                _juegoActivityClass.Dispose();
                _juegoActivityClass = null;
            }
#endif
        }

        private static void DestroyTex(ref Texture2D tex)
        {
            if (tex != null)
            {
                Destroy(tex);
                tex = null;
            }
        }

        public void RefreshPrefs()
        {
            _mode = (TouchVisibilityMode)AndroidPortBootstrap.ReadLauncherInt("PC_TouchMode", PlayerPrefs.GetInt("PC_TouchMode", 0));
            _lastLayoutW = -1; // Force reload of custom positions, scale, style & button map from prefs
            RefreshGamepadPresence();
            if (_mode == TouchVisibilityMode.Always) _touchVisible = true;
            else if (_mode == TouchVisibilityMode.Off && _hasPhysicalGamepad) _touchVisible = false;
        }

        private Rect _lastSafeArea;

        private void InitButtons()
        {
            // 10 hitbox entries (9 visible controls):
            //   0 interact    = pad_interact    -> Right Button (4)  CONFIRM/INTERACT/USE   [Xbox A]
            //   1 run         = pad_run         -> Down Button (2)   CANCEL/HOLD TO RUN     [Xbox B]
            //   2 aim         = pad_shoot       -> Combat Raise (21) RED CROSSHAIR (toggle) [Xbox LT]
            //   3 shoot       = pad_reload      -> Combat Shoot (20) REVOLVER               [Xbox RT]
            //   4 reload      = pad_ammo_reload -> Combat Reload (22) BULLETS+ARROWS        [Xbox X]
            //   5 lantern     = pad_lantern     -> Left Button (3)   FLASHLIGHT/GRENADE     [Xbox Y]
            //   6 map         = pad_map_inv[L]  -> Middle Button (6) MAP
            //   7 inv         = pad_map_inv[R]  -> L Button (8)      INVENTORY/SWITCH WEAPON
            //   8 pause       = pad_pause[L]    -> Start Button (5)  PAUSE
            //   9 menu        = pad_pause[R]    -> Quick Menu overlay
            _buttons = new TouchBtn[]
            {
                new TouchBtn { Id = "interact",   AssignedKey = "interact", Label = "ACT",  XboxLabel = "A",     XboxColor = new Color(0.30f, 0.85f, 0.39f, 1f), ActionId = 4,  SecondaryActionId = -1, IconName = "pad_interact",    HideIfIcon = true, PlateHalf = -1, FingerId = -1 },
                new TouchBtn { Id = "run",        AssignedKey = "run",      Label = "RUN",  XboxLabel = "B",     XboxColor = new Color(0.90f, 0.27f, 0.27f, 1f), ActionId = 2,  SecondaryActionId = -1, IconName = "pad_run",         HideIfIcon = true, PlateHalf = -1, FingerId = -1 },
                new TouchBtn { Id = "aim",        AssignedKey = "aim",      Label = "AIM",  XboxLabel = "LT",    XboxColor = new Color(0.81f, 0.84f, 0.88f, 1f), ActionId = 21, SecondaryActionId = -1, IconName = "pad_shoot",       HideIfIcon = true, PlateHalf = -1, FingerId = -1 },
                new TouchBtn { Id = "shoot",      AssignedKey = "shoot",    Label = "FIRE", XboxLabel = "RT",    XboxColor = new Color(0.91f, 0.35f, 0.31f, 1f), ActionId = 20, SecondaryActionId = -1, IconName = "pad_reload",      HideIfIcon = true, PlateHalf = -1, FingerId = -1 },
                new TouchBtn { Id = "reload",     AssignedKey = "reload",   Label = "REL",  XboxLabel = "X",     XboxColor = new Color(0.23f, 0.62f, 1.00f, 1f), ActionId = 22, SecondaryActionId = -1, IconName = "pad_ammo_reload", HideIfIcon = true, PlateHalf = -1, FingerId = -1 },
                new TouchBtn { Id = "lantern",    AssignedKey = "lantern",  Label = "LUZ",  XboxLabel = "Y",     XboxColor = new Color(0.96f, 0.77f, 0.22f, 1f), ActionId = 3,  SecondaryActionId = -1, IconName = "pad_lantern",     HideIfIcon = true, PlateHalf = -1, FingerId = -1 },
                new TouchBtn { Id = "map_inv",    AssignedKey = "map",      Label = "MAP",  XboxLabel = "MAP",   XboxColor = new Color(0.73f, 0.78f, 0.83f, 1f), ActionId = 6,  SecondaryActionId = -1, IconName = "pad_map_inv",     HideIfIcon = true, PlateHalf = 0,  FingerId = -1 },
                new TouchBtn { Id = "map_inv",    AssignedKey = "inv",      Label = "INV",  XboxLabel = "INV",   XboxColor = new Color(0.73f, 0.78f, 0.83f, 1f), ActionId = 8,  SecondaryActionId = -1, IconName = "pad_map_inv",     HideIfIcon = true, PlateHalf = 1,  FingerId = -1 },
                new TouchBtn { Id = "pause_menu", AssignedKey = "pause",    Label = "PAU",  XboxLabel = "PAU",   XboxColor = new Color(0.73f, 0.78f, 0.83f, 1f), ActionId = 5,  SecondaryActionId = -1, IconName = "pad_pause",       HideIfIcon = true, PlateHalf = 0,  FingerId = -1 },
                new TouchBtn { Id = "pause_menu", AssignedKey = "menu",     Label = "MENU", XboxLabel = "MENU",  XboxColor = new Color(0.73f, 0.78f, 0.83f, 1f), ActionId = -1, SecondaryActionId = -1, IconName = "pad_pause",       HideIfIcon = true, PlateHalf = 1, IsQuickMenu = true, FingerId = -1 },
            };
            _btnSeen = new bool[_buttons.Length];
        }

        private Texture2D GetIconForName(string iconName)
        {
            switch (iconName)
            {
                case "pad_interact":    return _interactTex;
                case "pad_run":         return _runTex;
                case "pad_reload":      return _reloadTex;
                case "pad_ammo_reload": return _ammoReloadTex;
                case "pad_shoot":       return _shootTex;
                case "pad_lantern":     return _lanternTex;
                case "pad_map_inv":     return _mapInvPlateTex;
                case "pad_pause":       return _pausePlateTex;
                default:                return null;
            }
        }

        private void ApplyActionToButton(ref TouchBtn btn, string actionKey)
        {
            string key = string.IsNullOrEmpty(actionKey) ? btn.Id : actionKey.ToLowerInvariant();
            switch (key)
            {
                case "run":
                    btn.AssignedKey = "run"; btn.ActionId = 2; btn.Label = "RUN";
                    btn.XboxLabel = "B"; btn.XboxColor = new Color(0.90f, 0.27f, 0.27f, 1f);
                    btn.IconName = "pad_run";
                    break;
                case "aim":
                    btn.AssignedKey = "aim"; btn.ActionId = 21; btn.Label = "AIM";
                    btn.XboxLabel = "LT"; btn.XboxColor = new Color(0.81f, 0.84f, 0.88f, 1f);
                    btn.IconName = "pad_shoot";
                    break;
                case "shoot":
                    btn.AssignedKey = "shoot"; btn.ActionId = 20; btn.Label = "FIRE";
                    btn.XboxLabel = "RT"; btn.XboxColor = new Color(0.91f, 0.35f, 0.31f, 1f);
                    btn.IconName = "pad_reload";
                    break;
                case "reload":
                    btn.AssignedKey = "reload"; btn.ActionId = 22; btn.Label = "REL";
                    btn.XboxLabel = "X"; btn.XboxColor = new Color(0.23f, 0.62f, 1.00f, 1f);
                    btn.IconName = "pad_ammo_reload";
                    break;
                case "lantern":
                    btn.AssignedKey = "lantern"; btn.ActionId = 3; btn.Label = "LUZ";
                    btn.XboxLabel = "Y"; btn.XboxColor = new Color(0.96f, 0.77f, 0.22f, 1f);
                    btn.IconName = "pad_lantern";
                    break;
                case "map":
                    btn.AssignedKey = "map"; btn.ActionId = 6; btn.Label = "MAP";
                    btn.XboxLabel = "VIEW"; btn.XboxColor = new Color(0.61f, 0.71f, 0.80f, 1f);
                    btn.IconName = "";
                    break;
                case "inv":
                    btn.AssignedKey = "inv"; btn.ActionId = 8; btn.Label = "INV";
                    btn.XboxLabel = "LB"; btn.XboxColor = new Color(0.73f, 0.78f, 0.83f, 1f);
                    btn.IconName = "";
                    break;
                case "pause":
                    btn.AssignedKey = "pause"; btn.ActionId = 5; btn.Label = "PAU";
                    btn.XboxLabel = "START"; btn.XboxColor = new Color(0.73f, 0.78f, 0.83f, 1f);
                    btn.IconName = "";
                    break;
                default:
                    btn.AssignedKey = "interact"; btn.ActionId = 4; btn.Label = "ACT";
                    btn.XboxLabel = "A"; btn.XboxColor = new Color(0.30f, 0.85f, 0.39f, 1f);
                    btn.IconName = "pad_interact";
                    break;
            }
            btn.IconTex = GetIconForName(btn.IconName);
        }

        private static Dictionary<string, string> ParseCustomMap(string raw)
        {
            var dict = new Dictionary<string, string>(StringComparer.OrdinalIgnoreCase);
            if (string.IsNullOrEmpty(raw)) return dict;
            string[] entries = raw.Split(';');
            for (int i = 0; i < entries.Length; i++)
            {
                string e = entries[i];
                int eq = e.IndexOf('=');
                if (eq <= 0) continue;
                string slot = e.Substring(0, eq).Trim();
                string act = e.Substring(eq + 1).Trim();
                if (!string.IsNullOrEmpty(slot) && !string.IsNullOrEmpty(act))
                {
                    dict[slot] = act;
                }
            }
            return dict;
        }

        private void ApplyCustomButtonMap(string rawMap)
        {
            if (_buttons == null || _buttons.Length < 6) return;
            var map = ParseCustomMap(rawMap);
            for (int i = 0; i < 6; i++)
            {
                string actKey = map.TryGetValue(_buttons[i].Id, out string mapped) ? mapped : _buttons[i].Id;
                ApplyActionToButton(ref _buttons[i], actKey);
            }
        }

        private static Vector2 MapToSafeArea(float nx, float ny, float sx, float sy, float sw, float sh)
        {
            return new Vector2(sx + nx * sw, sy + ny * sh);
        }

        private static Dictionary<string, Vector2> ParseCustomLayout(string raw)
        {
            var dict = new Dictionary<string, Vector2>(StringComparer.OrdinalIgnoreCase);
            if (string.IsNullOrEmpty(raw)) return dict;
            string[] entries = raw.Split(';');
            for (int i = 0; i < entries.Length; i++)
            {
                string e = entries[i];
                int eq = e.IndexOf('=');
                if (eq <= 0) continue;
                string id = e.Substring(0, eq).Trim();
                string val = e.Substring(eq + 1).Trim();
                int comma = val.IndexOf(',');
                if (comma <= 0) continue;
                if (float.TryParse(val.Substring(0, comma).Trim(), System.Globalization.NumberStyles.Float, System.Globalization.CultureInfo.InvariantCulture, out float x)
                    && float.TryParse(val.Substring(comma + 1).Trim(), System.Globalization.NumberStyles.Float, System.Globalization.CultureInfo.InvariantCulture, out float y))
                {
                    dict[id] = new Vector2(Mathf.Clamp(x, 0.04f, 0.96f), Mathf.Clamp(y, 0.04f, 0.96f));
                }
            }
            return dict;
        }

        private void ApplyLayoutForAspect(int screenW, int screenH)
        {
            if (_buttons == null || _buttons.Length < 10) return;
            if (screenW <= 0 || screenH <= 0) return;
            _lastLayoutW = screenW;
            _lastLayoutH = screenH;

            Rect sa = Screen.safeArea;
            _lastSafeArea = sa;
            float invW = 1f / Mathf.Max(1, screenW);
            float invH = 1f / Mathf.Max(1, screenH);
            float sx = sa.width > 10f ? sa.x * invW : 0f;
            float sy = sa.height > 10f ? (screenH - (sa.y + sa.height)) * invH : 0f;
            float sw = sa.width > 10f ? sa.width * invW : 1f;
            float sh = sa.height > 10f ? sa.height * invH : 1f;

            float aspect = (float)screenW / Mathf.Max(1, screenH);
            bool is43 = aspect < 1.5f;

            int scalePct = Mathf.Clamp(AndroidPortBootstrap.ReadLauncherInt("PC_TouchScale", 100), 75, 130);
            _touchScale = scalePct * 0.01f;
            _touchStyle = Mathf.Clamp(AndroidPortBootstrap.ReadLauncherInt("PC_TouchStyle", 0), 0, 1);

            string rawMap = AndroidPortBootstrap.ReadLauncherString("PC_TouchMap", "");
            ApplyCustomButtonMap(rawMap);

            string rawLayout = AndroidPortBootstrap.ReadLauncherString(is43 ? "PC_TouchLayout43" : "PC_TouchLayout169", "");
            var custom = ParseCustomLayout(rawLayout);

            if (is43)
            {
                _stickNormPos = custom.TryGetValue("stick", out Vector2 sPos) ? sPos : MapToSafeArea(0.155f, 0.775f, sx, sy, sw, sh);
                _stickRadiusFrac = 0.115f * _touchScale;

                _buttons[0].NormPos = custom.TryGetValue("interact", out Vector2 p0) ? p0 : MapToSafeArea(0.885f, 0.805f, sx, sy, sw, sh);
                _buttons[0].RadiusFrac = 0.074f * _touchScale;
                _buttons[1].NormPos = custom.TryGetValue("run", out Vector2 p1) ? p1 : MapToSafeArea(0.745f, 0.835f, sx, sy, sw, sh);
                _buttons[1].RadiusFrac = 0.058f * _touchScale;
                _buttons[2].NormPos = custom.TryGetValue("aim", out Vector2 p2) ? p2 : MapToSafeArea(0.755f, 0.645f, sx, sy, sw, sh);
                _buttons[2].RadiusFrac = 0.064f * _touchScale;
                _buttons[3].NormPos = custom.TryGetValue("shoot", out Vector2 p3) ? p3 : MapToSafeArea(0.890f, 0.615f, sx, sy, sw, sh);
                _buttons[3].RadiusFrac = 0.068f * _touchScale;
                _buttons[4].NormPos = custom.TryGetValue("reload", out Vector2 p4) ? p4 : MapToSafeArea(0.895f, 0.455f, sx, sy, sw, sh);
                _buttons[4].RadiusFrac = 0.052f * _touchScale;
                _buttons[5].NormPos = custom.TryGetValue("lantern", out Vector2 p5) ? p5 : MapToSafeArea(0.105f, 0.455f, sx, sy, sw, sh);
                _buttons[5].RadiusFrac = 0.056f * _touchScale;

                float plateH = 0.078f * _touchScale;
                float plateW = plateH * (240f / 140f);
                Vector2 miPos = custom.TryGetValue("map_inv", out Vector2 pm) ? pm : MapToSafeArea(0.340f, 0.085f, sx, sy, sw, sh);
                _buttons[6].NormPos = miPos; _buttons[6].WidthFrac = plateW; _buttons[6].HeightFrac = plateH;
                _buttons[7].NormPos = miPos; _buttons[7].WidthFrac = plateW; _buttons[7].HeightFrac = plateH;
                Vector2 pzPos = custom.TryGetValue("pause_menu", out Vector2 pp) ? pp : MapToSafeArea(0.660f, 0.085f, sx, sy, sw, sh);
                _buttons[8].NormPos = pzPos; _buttons[8].WidthFrac = plateW; _buttons[8].HeightFrac = plateH;
                _buttons[9].NormPos = pzPos; _buttons[9].WidthFrac = plateW; _buttons[9].HeightFrac = plateH;
            }
            else
            {
                _stickNormPos = custom.TryGetValue("stick", out Vector2 sPos) ? sPos : MapToSafeArea(0.135f, 0.745f, sx, sy, sw, sh);
                _stickRadiusFrac = 0.125f * _touchScale;

                _buttons[0].NormPos = custom.TryGetValue("interact", out Vector2 p0) ? p0 : MapToSafeArea(0.895f, 0.800f, sx, sy, sw, sh);
                _buttons[0].RadiusFrac = 0.080f * _touchScale;
                _buttons[1].NormPos = custom.TryGetValue("run", out Vector2 p1) ? p1 : MapToSafeArea(0.790f, 0.830f, sx, sy, sw, sh);
                _buttons[1].RadiusFrac = 0.062f * _touchScale;
                _buttons[2].NormPos = custom.TryGetValue("aim", out Vector2 p2) ? p2 : MapToSafeArea(0.800f, 0.635f, sx, sy, sw, sh);
                _buttons[2].RadiusFrac = 0.066f * _touchScale;
                _buttons[3].NormPos = custom.TryGetValue("shoot", out Vector2 p3) ? p3 : MapToSafeArea(0.900f, 0.600f, sx, sy, sw, sh);
                _buttons[3].RadiusFrac = 0.072f * _touchScale;
                _buttons[4].NormPos = custom.TryGetValue("reload", out Vector2 p4) ? p4 : MapToSafeArea(0.905f, 0.435f, sx, sy, sw, sh);
                _buttons[4].RadiusFrac = 0.056f * _touchScale;
                _buttons[5].NormPos = custom.TryGetValue("lantern", out Vector2 p5) ? p5 : MapToSafeArea(0.095f, 0.435f, sx, sy, sw, sh);
                _buttons[5].RadiusFrac = 0.058f * _touchScale;

                float plateH = 0.088f * _touchScale;
                float plateW = plateH * (240f / 140f);
                Vector2 miPos = custom.TryGetValue("map_inv", out Vector2 pm) ? pm : MapToSafeArea(0.380f, 0.090f, sx, sy, sw, sh);
                _buttons[6].NormPos = miPos; _buttons[6].WidthFrac = plateW; _buttons[6].HeightFrac = plateH;
                _buttons[7].NormPos = miPos; _buttons[7].WidthFrac = plateW; _buttons[7].HeightFrac = plateH;
                Vector2 pzPos = custom.TryGetValue("pause_menu", out Vector2 pp) ? pp : MapToSafeArea(0.620f, 0.090f, sx, sy, sw, sh);
                _buttons[8].NormPos = pzPos; _buttons[8].WidthFrac = plateW; _buttons[8].HeightFrac = plateH;
                _buttons[9].NormPos = pzPos; _buttons[9].WidthFrac = plateW; _buttons[9].HeightFrac = plateH;
            }
        }

        private void InitJavaBridge()
        {
#if UNITY_ANDROID && !UNITY_EDITOR
            try
            {
                _juegoActivityClass = new AndroidJavaClass("es.kbretro.paiscoronario.JuegoActivity");
                IntPtr rawCls = _juegoActivityClass.GetRawClass();
                if (rawCls != IntPtr.Zero)
                {
                    _clsGlobalRef = AndroidJNI.NewGlobalRef(rawCls);
                    _fidPadActivo = AndroidJNI.GetStaticFieldID(_clsGlobalRef, "padActivo", "Z");
                    _fidPadButtons = AndroidJNI.GetStaticFieldID(_clsGlobalRef, "padButtons", "I");
                    _midConsumeLatch = AndroidJNI.GetStaticMethodID(_clsGlobalRef, "consumePadDownLatch", "()I");
                    _fidPadLX = AndroidJNI.GetStaticFieldID(_clsGlobalRef, "padLX", "F");
                    _fidPadLY = AndroidJNI.GetStaticFieldID(_clsGlobalRef, "padLY", "F");
                    _fidPadRX = AndroidJNI.GetStaticFieldID(_clsGlobalRef, "padRX", "F");
                    _fidPadRY = AndroidJNI.GetStaticFieldID(_clsGlobalRef, "padRY", "F");
                    _fidPadHatX = AndroidJNI.GetStaticFieldID(_clsGlobalRef, "padHatX", "F");
                    _fidPadHatY = AndroidJNI.GetStaticFieldID(_clsGlobalRef, "padHatY", "F");
                    _fidPadL2 = AndroidJNI.GetStaticFieldID(_clsGlobalRef, "padL2", "F");
                    _fidPadR2 = AndroidJNI.GetStaticFieldID(_clsGlobalRef, "padR2", "F");
                    _jniRawReady = _clsGlobalRef != IntPtr.Zero
                        && _fidPadActivo != IntPtr.Zero
                        && _fidPadButtons != IntPtr.Zero
                        && _midConsumeLatch != IntPtr.Zero
                        && _fidPadLX != IntPtr.Zero
                        && _fidPadLY != IntPtr.Zero
                        && _fidPadRX != IntPtr.Zero
                        && _fidPadRY != IntPtr.Zero
                        && _fidPadHatX != IntPtr.Zero
                        && _fidPadHatY != IntPtr.Zero
                        && _fidPadL2 != IntPtr.Zero
                        && _fidPadR2 != IntPtr.Zero;
                }
            }
            catch (Exception)
            {
                _juegoActivityClass = null;
                _jniRawReady = false;
            }
#endif
        }

        private void InitRewiredTypes()
        {
            _reInputType = Type.GetType("Rewired.ReInput, Rewired_Core");
            if (_reInputType == null) return;
            _isReadyProp = _reInputType.GetProperty("isReady", BindingFlags.Public | BindingFlags.Static);
            _playersProp = _reInputType.GetProperty("players", BindingFlags.Public | BindingFlags.Static);
            _inputUpdateEvent = _reInputType.GetEvent("InputSourceUpdateEvent", BindingFlags.Public | BindingFlags.Static);
            TrySubscribeRewired();
        }

        private void TrySubscribeRewired()
        {
            if (_rewiredSubscribed || _reInputType == null || _isReadyProp == null || _inputUpdateEvent == null) return;
            try
            {
                bool ready = (bool)_isReadyProp.GetValue(null, null);
                if (!ready) return;
                var mi = typeof(CrowCountryTouchControls).GetMethod(nameof(OnInputSourceUpdate), BindingFlags.NonPublic | BindingFlags.Instance);
                _inputUpdateHandler = Delegate.CreateDelegate(_inputUpdateEvent.EventHandlerType, this, mi);
                _inputUpdateEvent.AddEventHandler(null, _inputUpdateHandler);
                _rewiredSubscribed = true;
                ResolveCustomController();
            }
            catch (Exception)
            {
                _rewiredSubscribed = false;
            }
        }

        private void UnsubscribeRewired()
        {
            if (!_rewiredSubscribed || _inputUpdateEvent == null || _inputUpdateHandler == null) return;
            try
            {
                _inputUpdateEvent.RemoveEventHandler(null, _inputUpdateHandler);
            }
            catch (Exception) { }
            _rewiredSubscribed = false;
            _customController = null;
        }

        private void ResolveCustomController()
        {
            if (_playersProp == null) return;
            object players = _playersProp.GetValue(null, null);
            if (players == null) return;
            var getPlayer = players.GetType().GetMethod("GetPlayer", new[] { typeof(int) });
            object player = getPlayer != null ? getPlayer.Invoke(players, new object[] { 0 }) : null;
            if (player == null) return;
            var controllers = player.GetType().GetProperty("controllers")?.GetValue(player, null);
            if (controllers == null) return;

            var ccType = Type.GetType("Rewired.CustomController, Rewired_Core");
            if (ccType == null) return;

            // Avoid MakeGenericMethod in IL2CPP AOT: iterate non-generic CustomControllers IList
            var customListProp = controllers.GetType().GetProperty("CustomControllers", BindingFlags.Public | BindingFlags.Instance);
            var customList = customListProp != null ? customListProp.GetValue(controllers, null) as System.Collections.IList : null;
            if (customList != null)
            {
                var tagProp = ccType.GetProperty("tag", BindingFlags.Public | BindingFlags.Instance);
                var nameProp = ccType.GetProperty("name", BindingFlags.Public | BindingFlags.Instance);
                for (int i = 0; i < customList.Count; i++)
                {
                    object cc = customList[i];
                    if (cc == null) continue;
                    string tag = tagProp != null ? tagProp.GetValue(cc, null) as string : null;
                    string cname = nameProp != null ? nameProp.GetValue(cc, null) as string : null;
                    if (tag == CustomControllerTag || cname == CustomControllerTag)
                    {
                        _customController = cc;
                        break;
                    }
                }
                if (_customController == null && customList.Count > 0)
                {
                    _customController = customList[0];
                }
            }

            if (_customController == null)
            {
                // Check ReInput.controllers.CustomControllers and attach to Player0 if found
                var reCtrls = _reInputType.GetProperty("controllers", BindingFlags.Public | BindingFlags.Static)?.GetValue(null, null);
                var reCustomList = reCtrls?.GetType().GetProperty("CustomControllers", BindingFlags.Public | BindingFlags.Instance)?.GetValue(reCtrls, null) as System.Collections.IList;
                if (reCustomList != null && reCustomList.Count > 0)
                {
                    object found = reCustomList[0];
                    var tagProp = ccType.GetProperty("tag", BindingFlags.Public | BindingFlags.Instance);
                    var nameProp = ccType.GetProperty("name", BindingFlags.Public | BindingFlags.Instance);
                    for (int i = 0; i < reCustomList.Count; i++)
                    {
                        object cc = reCustomList[i];
                        if (cc == null) continue;
                        string tag = tagProp != null ? tagProp.GetValue(cc, null) as string : null;
                        string cname = nameProp != null ? nameProp.GetValue(cc, null) as string : null;
                        if (tag == CustomControllerTag || cname == CustomControllerTag)
                        {
                            found = cc;
                            break;
                        }
                    }
                    var ctrlBaseType = Type.GetType("Rewired.Controller, Rewired_Core");
                    var addMethod = ctrlBaseType != null ? controllers.GetType().GetMethod("AddController", new[] { ctrlBaseType, typeof(bool) }) : null;
                    if (found != null && addMethod != null)
                    {
                        addMethod.Invoke(controllers, new[] { found, true });
                        _customController = found;
                    }
                }
            }

            if (_customController != null)
            {
                _setAxisValueMethod = ccType.GetMethod("SetAxisValue", new[] { typeof(int), typeof(float) });
                _setButtonValueMethod = ccType.GetMethod("SetButtonValue", new[] { typeof(int), typeof(bool) });
                _setAxisVoid = null;
                _setAxisBool = null;
                _setButtonVoid = null;
                _setButtonBool = null;
                if (_setAxisValueMethod != null)
                {
                    try
                    {
                        if (_setAxisValueMethod.ReturnType == typeof(bool))
                            _setAxisBool = (Func<int, float, bool>)Delegate.CreateDelegate(typeof(Func<int, float, bool>), _customController, _setAxisValueMethod);
                        else if (_setAxisValueMethod.ReturnType == typeof(void))
                            _setAxisVoid = (Action<int, float>)Delegate.CreateDelegate(typeof(Action<int, float>), _customController, _setAxisValueMethod);
                    }
                    catch (Exception) { }
                }
                if (_setButtonValueMethod != null)
                {
                    try
                    {
                        if (_setButtonValueMethod.ReturnType == typeof(bool))
                            _setButtonBool = (Func<int, bool, bool>)Delegate.CreateDelegate(typeof(Func<int, bool, bool>), _customController, _setButtonValueMethod);
                        else if (_setButtonValueMethod.ReturnType == typeof(void))
                            _setButtonVoid = (Action<int, bool>)Delegate.CreateDelegate(typeof(Action<int, bool>), _customController, _setButtonValueMethod);
                    }
                    catch (Exception) { }
                }
            }

            EnsureGamepadAssignedAndNoKeyboard(player, controllers);
        }

        private void EnsureGamepadAssignedAndNoKeyboard(object player = null, object controllers = null)
        {
            if (_reInputType == null || _isReadyProp == null || _playersProp == null) return;
            try
            {
                if (!(bool)_isReadyProp.GetValue(null, null)) return;
                if (player == null)
                {
                    object players = _playersProp.GetValue(null, null);
                    if (players == null) return;
                    var getPlayer = players.GetType().GetMethod("GetPlayer", new[] { typeof(int) });
                    player = getPlayer != null ? getPlayer.Invoke(players, new object[] { 0 }) : null;
                    if (player == null) return;
                }
                if (controllers == null)
                {
                    controllers = player.GetType().GetProperty("controllers")?.GetValue(player, null);
                    if (controllers == null) return;
                }

#if UNITY_ANDROID && !UNITY_EDITOR
                // Prevent Crow Country from thinking a Keyboard/Mouse is the active controller on Android
                var hasKbProp = controllers.GetType().GetProperty("hasKeyboard", BindingFlags.Public | BindingFlags.Instance);
                if (hasKbProp != null && hasKbProp.CanWrite && (bool)hasKbProp.GetValue(controllers, null))
                {
                    hasKbProp.SetValue(controllers, false, null);
                }
                var hasMouseProp = controllers.GetType().GetProperty("hasMouse", BindingFlags.Public | BindingFlags.Instance);
                if (hasMouseProp != null && hasMouseProp.CanWrite && (bool)hasMouseProp.GetValue(controllers, null))
                {
                    hasMouseProp.SetValue(controllers, false, null);
                }
#endif

                // Auto-assign any Rewired Joysticks to Player0 if not already assigned
                var reControllersProp = _reInputType.GetProperty("controllers", BindingFlags.Public | BindingFlags.Static);
                object reControllers = reControllersProp != null ? reControllersProp.GetValue(null, null) : null;
                if (reControllers != null)
                {
#if UNITY_ANDROID && !UNITY_EDITOR
                    // Disable global Keyboard controller on Android so Crow Country never falls back to Keyboard prompts
                    var kbObj = reControllers.GetType().GetProperty("Keyboard", BindingFlags.Public | BindingFlags.Instance)?.GetValue(reControllers, null);
                    if (kbObj != null)
                    {
                        var kbEnabled = kbObj.GetType().GetProperty("enabled", BindingFlags.Public | BindingFlags.Instance);
                        if (kbEnabled != null && kbEnabled.CanWrite && (bool)kbEnabled.GetValue(kbObj, null))
                        {
                            kbEnabled.SetValue(kbObj, false, null);
                        }
                    }
#endif
                    var joysticksProp = reControllers.GetType().GetProperty("Joysticks", BindingFlags.Public | BindingFlags.Instance);
                    var joysticks = joysticksProp != null ? joysticksProp.GetValue(reControllers, null) as System.Collections.IList : null;
                    if (joysticks != null && joysticks.Count > 0)
                    {
                        var ctrlBaseType = Type.GetType("Rewired.Controller, Rewired_Core");
                        var containsMethod = ctrlBaseType != null ? controllers.GetType().GetMethod("ContainsController", new[] { ctrlBaseType }) : null;
                        var addMethod = ctrlBaseType != null ? controllers.GetType().GetMethod("AddController", new[] { ctrlBaseType, typeof(bool) }) : null;
                        if (containsMethod != null && addMethod != null)
                        {
                            for (int i = 0; i < joysticks.Count; i++)
                            {
                                object j = joysticks[i];
                                if (j == null) continue;
                                bool has = (bool)containsMethod.Invoke(controllers, new[] { j });
                                if (!has)
                                {
                                    addMethod.Invoke(controllers, new[] { j, true });
                                }
                            }
                        }
                    }
                }
            }
            catch (Exception) { }
        }

        private static float ApplyDeadzone(float v, float deadzone = StickDeadzone)
        {
            return Mathf.Abs(v) < deadzone ? 0f : Mathf.Clamp(v, -1f, 1f);
        }

        private bool IsTouchActionHeld(int actionId)
        {
            if (actionId < 0 || _buttons == null) return false;
            for (int i = 0; i < _buttons.Length; i++)
            {
                if (_buttons[i].Held && (_buttons[i].ActionId == actionId || _buttons[i].SecondaryActionId == actionId))
                {
                    return true;
                }
            }
            return false;
        }

        private readonly bool[] _frameButtons = new bool[15];
        private readonly float[] _frameAxes = new float[6];

        private void SampleCombinedInput()
        {
            int pButtons = 0;
            int pLatch = 0;
            bool pPadActivo = false;
            float pLX = 0f, pLY = 0f, pRX = 0f, pRY = 0f, pHX = 0f, pHY = 0f, pL2 = 0f, pR2 = 0f;
#if UNITY_ANDROID && !UNITY_EDITOR
            if (_jniRawReady)
            {
                try
                {
                    pPadActivo = AndroidJNI.GetStaticBooleanField(_clsGlobalRef, _fidPadActivo);
                    pButtons = AndroidJNI.GetStaticIntField(_clsGlobalRef, _fidPadButtons);
                    pLatch = AndroidJNI.CallStaticIntMethod(_clsGlobalRef, _midConsumeLatch, EmptyJValues);
                    if (pPadActivo)
                    {
                        pLX = AndroidJNI.GetStaticFloatField(_clsGlobalRef, _fidPadLX);
                        pLY = AndroidJNI.GetStaticFloatField(_clsGlobalRef, _fidPadLY);
                        pRX = AndroidJNI.GetStaticFloatField(_clsGlobalRef, _fidPadRX);
                        pRY = AndroidJNI.GetStaticFloatField(_clsGlobalRef, _fidPadRY);
                        pHX = AndroidJNI.GetStaticFloatField(_clsGlobalRef, _fidPadHatX);
                        pHY = AndroidJNI.GetStaticFloatField(_clsGlobalRef, _fidPadHatY);
                        pL2 = AndroidJNI.GetStaticFloatField(_clsGlobalRef, _fidPadL2);
                        pR2 = AndroidJNI.GetStaticFloatField(_clsGlobalRef, _fidPadR2);
                    }
                }
                catch (Exception) { }
            }
            else if (_juegoActivityClass != null)
            {
                try
                {
                    pPadActivo = _juegoActivityClass.GetStatic<bool>("padActivo");
                    pButtons = _juegoActivityClass.GetStatic<int>("padButtons");
                    pLatch = _juegoActivityClass.CallStatic<int>("consumePadDownLatch");
                    if (pPadActivo)
                    {
                        pLX = _juegoActivityClass.GetStatic<float>("padLX");
                        pLY = _juegoActivityClass.GetStatic<float>("padLY");
                        pRX = _juegoActivityClass.GetStatic<float>("padRX");
                        pRY = _juegoActivityClass.GetStatic<float>("padRY");
                        pHX = _juegoActivityClass.GetStatic<float>("padHatX");
                        pHY = _juegoActivityClass.GetStatic<float>("padHatY");
                        pL2 = _juegoActivityClass.GetStatic<float>("padL2");
                        pR2 = _juegoActivityClass.GetStatic<float>("padR2");
                    }
                }
                catch (Exception) { }
            }
            // Always prefer AndroidInputBridge on Android (both touchscreen and gamepad)
            // so PlayMaker actions never double-fire with Rewired's CustomController.
            AndroidInputBridge.PreferAndroidPad = true;
#else
            AndroidInputBridge.PreferAndroidPad = pPadActivo;
#endif
            int pEffective = pButtons | pLatch;

            // Only use Unity's positional JoystickButton fallback when no Android KeyEvent pad is active.
            // Mixing positional JoystickButton0..3 with Android KEYCODE_BUTTON_A/B/X/Y causes double-fire
            // (Confirm+Cancel simultaneously) on Nintendo-layout handhelds like Anbernic RG477M / Odin 2.
            bool jA = !pPadActivo && Input.GetKey(KeyCode.JoystickButton0);
            bool jB = !pPadActivo && Input.GetKey(KeyCode.JoystickButton1);
            bool jX = !pPadActivo && Input.GetKey(KeyCode.JoystickButton2);
            bool jY = !pPadActivo && Input.GetKey(KeyCode.JoystickButton3);
            bool jL1 = !pPadActivo && Input.GetKey(KeyCode.JoystickButton4);
            bool jR1 = !pPadActivo && Input.GetKey(KeyCode.JoystickButton5);
            bool jSelect = !pPadActivo && Input.GetKey(KeyCode.JoystickButton6);
            bool jStart = !pPadActivo && Input.GetKey(KeyCode.JoystickButton7);
            bool jL3 = !pPadActivo && Input.GetKey(KeyCode.JoystickButton8);
            bool jR3 = !pPadActivo && Input.GetKey(KeyCode.JoystickButton9);

            float lx = ApplyDeadzone(pLX, PhysicalStickDeadzone);
            float ly = ApplyDeadzone(-pLY, PhysicalStickDeadzone);
            float rx = ApplyDeadzone(pRX, PhysicalStickDeadzone);
            float ry = ApplyDeadzone(-pRY, PhysicalStickDeadzone);

            if (_stickFingerId != -1 || _stickValue.sqrMagnitude > 0.0001f)
            {
                lx = _stickValue.x;
                ly = _stickValue.y;
            }

            // Horizontal touch-drag camera rotation drives the RX axis smoothly
            if (Mathf.Abs(_touchCamSmoothRX) > 0.01f && Mathf.Abs(rx) < 0.05f)
            {
                rx = Mathf.Clamp(_touchCamSmoothRX, -1f, 1f);
            }

            // Keep DPAD X/Y separate from LX/LY so analog/touch stick never triggers
            // Control Mode Check Con's 'using dpad' tank-controls mode (menus read LX/LY directly).
            float dx = ApplyDeadzone(pHX, PhysicalStickDeadzone);
            float dy = ApplyDeadzone(-pHY, PhysicalStickDeadzone);
            if ((pEffective & BIT_DPAD_RIGHT) != 0) dx = 1f;
            else if ((pEffective & BIT_DPAD_LEFT) != 0) dx = -1f;
            if ((pEffective & BIT_DPAD_UP) != 0) dy = 1f;
            else if ((pEffective & BIT_DPAD_DOWN) != 0) dy = -1f;

            bool bA = (pEffective & BIT_A) != 0 || jA;
            bool bB = (pEffective & BIT_B) != 0 || jB;
            bool bX = (pEffective & BIT_X) != 0 || jX;
            bool bY = (pEffective & BIT_Y) != 0 || jY;
            bool bL1 = (pEffective & BIT_L1) != 0 || jL1;
            bool bR1 = (pEffective & BIT_R1) != 0 || jR1;
            bool bL2 = (pEffective & BIT_L2) != 0 || pL2 > 0.35f;
            bool bR2 = (pEffective & BIT_R2) != 0 || pR2 > 0.35f;

            // El apuntado fijo solo se cancela al abrir mapa, inventario o pausa
            if (IsTouchActionHeld(6) || IsTouchActionHeld(8) || IsTouchActionHeld(5)
                || (pEffective & (BIT_START | BIT_SELECT)) != 0 || !_touchVisible)
            {
                _aimToggle = false;
            }

            // Touch combat helpers: Aim (red crosshair) is a tap toggle; Shoot (revolver) & Reload only act while aiming
            bool touchAim = _aimToggle;
            bool touchShoot = IsTouchActionHeld(20);
            bool touchReload = IsTouchActionHeld(22);
            // Disparo y recarga solo actúan apuntando; nunca levantan el arma por su cuenta
            bool touchFireNow = touchShoot && touchAim;
            bool touchReloadNow = touchReload && touchAim;

            // Physical gamepad combat helpers matching UIButtonIcon.cs 100%:
            bool classicCombat = AndroidPortBootstrap.GetCombatControlsClassic();
            bool swappedSR = AndroidPortBootstrap.GetShootReloadSwapped();
            bool padRaise = classicCombat ? bR1 : bL2;
            bool padShoot = classicCombat ? (swappedSR ? bB : bA) : (swappedSR ? bR2 : bR1);
            bool padReload = classicCombat ? (swappedSR ? bA : bB) : (swappedSR ? bR1 : bR2);

            // Respect device button letters matching Crow Country's official icon sheets:
            // Xbox (2) / PS (1): Up=Y/△, Left=X/□, Right(confirm)=A/×, Down(cancel/run)=B/○
            // Nintendo (4):      Up=X,   Left=Y,   Right(confirm)=A,   Down(cancel/run)=B
            bool isNintendoLayout = (AndroidPortBootstrap.GetTargetControlMode() == 4);
            bool upBtn = isNintendoLayout ? bX : bY;
            bool leftBtn = isNintendoLayout ? bY : bX;

            // El táctil envía también el botón que enviaría el mando según el esquema de combate
            bool touchConfirm = classicCombat && (swappedSR ? touchReloadNow : touchFireNow);
            bool touchCancel = classicCombat && (swappedSR ? touchFireNow : touchReloadNow);

            _frameAxes[0] = lx;
            _frameAxes[1] = ly;
            _frameAxes[2] = rx;
            _frameAxes[3] = ry;
            _frameAxes[4] = dx;
            _frameAxes[5] = dy;

            _frameButtons[0] = upBtn || IsTouchActionHeld(0);                                          // Up Button (Walk back / Crowbar)
            _frameButtons[1] = bB || IsTouchActionHeld(2) || touchCancel;                                             // Down Button (Cancel / Hold to Run / Quick Turn)
            _frameButtons[2] = leftBtn || IsTouchActionHeld(3);                                        // Left Button (Flashlight / Grenade)
            _frameButtons[3] = bA || IsTouchActionHeld(4) || touchConfirm;                                             // Right Button (Confirm / Interact / Use)
            _frameButtons[4] = (pEffective & BIT_START) != 0 || jStart || IsTouchActionHeld(5);        // Start Button (Pause)
            _frameButtons[5] = (pEffective & BIT_SELECT) != 0 || jSelect || IsTouchActionHeld(6);      // Middle Button (Map)
            _frameButtons[6] = (bR1 && !padRaise) || IsTouchActionHeld(7);                             // R Button (Map / Exit Inventory)
            _frameButtons[7] = bL1 || IsTouchActionHeld(8);                                            // L Button (Inventory / Switch Weapon)
            _frameButtons[8] = (bR2 && !padRaise) || IsTouchActionHeld(9);                             // R2 Button (Run shoulder)
            _frameButtons[9] = bL2 || IsTouchActionHeld(10) || (touchAim && !classicCombat);                                           // L2 Button
            _frameButtons[10] = (pEffective & BIT_L3) != 0 || jL3;                                     // L3
            _frameButtons[11] = (pEffective & BIT_R3) != 0 || jR3;                                     // R3
            _frameButtons[12] = (padRaise && padShoot) || touchFireNow;                                // Combat Shoot
            _frameButtons[13] = padRaise || touchAim;                                            // Combat Raise
            _frameButtons[14] = (padRaise && padReload) || touchReloadNow;                             // Combat Reload
        }

        private void OnInputSourceUpdate()
        {
            if (_customController == null)
            {
                ResolveCustomController();
                if (_customController == null) return;
            }

            try
            {
                if (_setAxisBool != null)
                {
                    for (int i = 0; i < _frameAxes.Length; i++)
                    {
                        _setAxisBool(i, _frameAxes[i]);
                    }
                }
                else if (_setAxisVoid != null)
                {
                    for (int i = 0; i < _frameAxes.Length; i++)
                    {
                        _setAxisVoid(i, _frameAxes[i]);
                    }
                }
                else if (_setAxisValueMethod != null)
                {
                    for (int i = 0; i < _frameAxes.Length; i++)
                    {
                        _invokeArgs2[0] = i;
                        _invokeArgs2[1] = _frameAxes[i];
                        _setAxisValueMethod.Invoke(_customController, _invokeArgs2);
                    }
                }

                if (_setButtonBool != null)
                {
                    for (int i = 0; i < _frameButtons.Length; i++)
                    {
                        _setButtonBool(i, _frameButtons[i]);
                    }
                }
                else if (_setButtonVoid != null)
                {
                    for (int i = 0; i < _frameButtons.Length; i++)
                    {
                        _setButtonVoid(i, _frameButtons[i]);
                    }
                }
                else if (_setButtonValueMethod != null)
                {
                    // Button indices match RewiredAndroidSceneProcessor.ButtonActionIds
                    for (int i = 0; i < _frameButtons.Length; i++)
                    {
                        _invokeArgs2[0] = i;
                        _invokeArgs2[1] = _frameButtons[i];
                        _setButtonValueMethod.Invoke(_customController, _invokeArgs2);
                    }
                }
            }
            catch (Exception) { }
        }

        private void RefreshGamepadPresence()
        {
            bool any = false;
#if UNITY_ANDROID && !UNITY_EDITOR
            if (_juegoActivityClass != null)
            {
                try
                {
                    any = _juegoActivityClass.GetStatic<bool>("padActivo");
                }
                catch (Exception) { }
            }
#endif
            if (!any)
            {
                string[] names = Input.GetJoystickNames();
                if (names != null)
                {
                    for (int i = 0; i < names.Length; i++)
                    {
                        if (!string.IsNullOrEmpty(names[i])) { any = true; break; }
                    }
                }
            }
            _hasPhysicalGamepad = any;
            if (!_hasPhysicalGamepad && _mode == TouchVisibilityMode.Off)
            {
                _mode = TouchVisibilityMode.Auto;
                _touchVisible = true;
            }
            else if (_mode == TouchVisibilityMode.Auto && _hasPhysicalGamepad && Input.touchCount == 0)
            {
                _touchVisible = false;
            }
        }

        private void Update()
        {
            int curScene = UnityEngine.SceneManagement.SceneManager.GetActiveScene().handle;
            if (curScene != _lastSceneHandle)
            {
                _lastSceneHandle = curScene;
                _aimToggle = false;
                _camFingerId = -1;
                _touchCamRX = 0f;
                _touchCamSmoothRX = 0f;
            }

            if (Screen.width != _lastLayoutW || Screen.height != _lastLayoutH || Screen.safeArea != _lastSafeArea)
            {
                ApplyLayoutForAspect(Screen.width, Screen.height);
            }

            if (!_rewiredSubscribed)
            {
                TrySubscribeRewired();
            }

            if (Time.unscaledTime >= _nextJoystickPollTime)
            {
                _nextJoystickPollTime = Time.unscaledTime + 3.0f;
                EnsureGamepadAssignedAndNoKeyboard();
                RefreshGamepadPresence();
            }

            if (_mode == TouchVisibilityMode.Always)
            {
                _touchVisible = true;
            }
            else if (_mode == TouchVisibilityMode.Off && _hasPhysicalGamepad)
            {
                _touchVisible = false;
            }
            else if (_mode == TouchVisibilityMode.Auto)
            {
                if (Input.touchCount > 0) _touchVisible = true;
            }

            ProcessTouches();
            SampleCombinedInput();
            AndroidInputBridge.UpdateFrame(_frameButtons, _frameAxes);
        }

        private Rect GetButtonDrawRect(in TouchBtn btn, float w, float h, float minDim)
        {
            Vector2 bc = new Vector2(btn.NormPos.x * w, btn.NormPos.y * h);
            if (btn.WidthFrac > 0f && btn.HeightFrac > 0f)
            {
                float pw = btn.WidthFrac * minDim;
                float ph = btn.HeightFrac * minDim;
                if (btn.PlateHalf == 0)
                {
                    return new Rect(bc.x - pw * 0.5f, bc.y - ph * 0.5f, pw * 0.5f, ph);
                }
                if (btn.PlateHalf == 1)
                {
                    return new Rect(bc.x, bc.y - ph * 0.5f, pw * 0.5f, ph);
                }
                return new Rect(bc.x - pw * 0.5f, bc.y - ph * 0.5f, pw, ph);
            }
            float br = btn.RadiusFrac * minDim;
            return new Rect(bc.x - br, bc.y - br, br * 2f, br * 2f);
        }

        private bool HitTestButton(in TouchBtn btn, Vector2 guiPos, float w, float h, float minDim)
        {
            if (btn.WidthFrac > 0f && btn.HeightFrac > 0f)
            {
                Rect r = GetButtonDrawRect(btn, w, h, minDim);
                float padX = r.width * 0.08f;
                float padY = r.height * 0.16f;
                return guiPos.x >= r.xMin - padX && guiPos.x <= r.xMax + padX
                    && guiPos.y >= r.yMin - padY && guiPos.y <= r.yMax + padY;
            }
            Vector2 bc = new Vector2(btn.NormPos.x * w, btn.NormPos.y * h);
            float br = btn.RadiusFrac * minDim;
            return Vector2.Distance(guiPos, bc) <= br * 1.15f;
        }

        private void ProcessTouches()
        {
            float w = Screen.width;
            float h = Screen.height;
            float minDim = Mathf.Min(w, h);

            Vector2 stickDefault = new Vector2(w * _stickNormPos.x, h * _stickNormPos.y);
            float stickRadius = minDim * _stickRadiusFrac;

            if (!_touchVisible)
            {
                _stickFingerId = -1;
                _stickValue = Vector2.zero;
                _camFingerId = -1;
                _touchCamRX = 0f;
                _touchCamSmoothRX = 0f;
                _aimToggle = false;
                _aimWasDown = false;
                for (int i = 0; i < _buttons.Length; i++)
                {
                    _buttons[i].WasHeld = false;
                    _buttons[i].Held = false;
                    _buttons[i].FingerId = -1;
                }
                return;
            }

            bool stickSeen = false;
            bool camSeen = false;
            bool camMovedThisFrame = false;
            Array.Clear(_btnSeen, 0, _btnSeen.Length);
            bool openQuickMenu = false;

            for (int t = 0; t < Input.touchCount; t++)
            {
                Touch touch = Input.GetTouch(t);
                Vector2 guiPos = new Vector2(touch.position.x, h - touch.position.y);

                if (touch.phase == TouchPhase.Began)
                {
                    bool claimed = false;
                    for (int i = 0; i < _buttons.Length; i++)
                    {
                        if (_buttons[i].FingerId == -1 && HitTestButton(_buttons[i], guiPos, w, h, minDim))
                        {
                            _buttons[i].FingerId = touch.fingerId;
                            _buttons[i].Held = true;
                            _btnSeen[i] = true;
                            claimed = true;
                            if (!_buttons[i].WasHeld)
                            {
                                AndroidHaptics.Vibrate(0.38f, 0.045f, 0);
                                if (_buttons[i].IsQuickMenu)
                                {
                                    openQuickMenu = true;
                                }
                            }
                            break;
                        }
                    }
                    if (!claimed && _stickFingerId == -1 && Vector2.Distance(guiPos, stickDefault) <= stickRadius * 1.15f)
                    {
                        _stickFingerId = touch.fingerId;
                        _stickCenter = stickDefault;
                        stickSeen = true;
                        claimed = true;
                    }
                    if (!claimed && _camFingerId == -1)
                    {
                        // Any unclaimed touch on empty screen rotates camera horizontally on swipe
                        _camFingerId = touch.fingerId;
                        _camLastX = touch.position.x;
                        camSeen = true;
                    }
                }
                else if (touch.phase == TouchPhase.Moved || touch.phase == TouchPhase.Stationary)
                {
                    if (touch.fingerId == _stickFingerId)
                    {
                        stickSeen = true;
                        Vector2 delta = guiPos - _stickCenter;
                        Vector2 clamped = Vector2.ClampMagnitude(delta, stickRadius) / stickRadius;
                        _stickValue = new Vector2(clamped.x, -clamped.y);
                    }
                    if (touch.fingerId == _camFingerId)
                    {
                        camSeen = true;
                        float dxPx = touch.position.x - _camLastX;
                        _camLastX = touch.position.x;
                        if (Mathf.Abs(dxPx) > 1.2f)
                        {
                            float sens = 1.0f / Mathf.Max(8f, minDim * 0.018f);
                            _touchCamRX = Mathf.Clamp(dxPx * sens, -1f, 1f);
                            camMovedThisFrame = true;
                        }
                    }
                    for (int i = 0; i < _buttons.Length; i++)
                    {
                        if (_buttons[i].FingerId == touch.fingerId)
                        {
                            _btnSeen[i] = true;
                            _buttons[i].Held = true;
                        }
                    }
                }
            }

            if (!stickSeen)
            {
                _stickFingerId = -1;
                _stickValue = Vector2.zero;
            }
            if (!camSeen)
            {
                _camFingerId = -1;
                _touchCamRX = 0f;
            }
            else if (!camMovedThisFrame)
            {
                _touchCamRX = Mathf.MoveTowards(_touchCamRX, 0f, Time.unscaledDeltaTime * 9f);
            }
            float smoothRate = Mathf.Clamp01(Time.unscaledDeltaTime * (camSeen ? 18f : 14f));
            _touchCamSmoothRX = Mathf.Lerp(_touchCamSmoothRX, _touchCamRX, smoothRate);
            if (!camSeen && Mathf.Abs(_touchCamSmoothRX) < 0.02f) _touchCamSmoothRX = 0f;

            for (int i = 0; i < _buttons.Length; i++)
            {
                if (!_btnSeen[i])
                {
                    _buttons[i].FingerId = -1;
                    _buttons[i].Held = false;
                }
                _buttons[i].WasHeld = _buttons[i].Held;
            }

            // Apuntar: cada pulsación alterna el estado; sigue al botón asignado a Combat Raise (21)
            bool aimDown = IsTouchActionHeld(21);
            if (aimDown && !_aimWasDown) _aimToggle = !_aimToggle;
            _aimWasDown = aimDown;

            if (openQuickMenu)
            {
                _aimToggle = false;
#if UNITY_ANDROID && !UNITY_EDITOR
                if (_juegoActivityClass != null)
                {
                    try { _juegoActivityClass.CallStatic("abrirMenuDesdeUnity"); } catch (Exception) { }
                }
#endif
            }
        }

        private Texture2D LoadDrawableTexture(string resName)
        {
#if UNITY_ANDROID && !UNITY_EDITOR
            if (_juegoActivityClass == null || string.IsNullOrEmpty(resName)) return null;
            try
            {
                sbyte[] raw = _juegoActivityClass.CallStatic<sbyte[]>("leerDrawableBytes", resName);
                if (raw == null || raw.Length == 0) return null;
                byte[] bytes = new byte[raw.Length];
                Buffer.BlockCopy(raw, 0, bytes, 0, raw.Length);
                var tex = new Texture2D(2, 2, TextureFormat.RGBA32, false);
                if (tex.LoadImage(bytes, false))
                {
                    tex.wrapMode = TextureWrapMode.Clamp;
                    tex.filterMode = FilterMode.Bilinear;
                    return tex;
                }
                Destroy(tex);
            }
            catch (Exception) { }
#endif
            return null;
        }

        private static Texture2D MakeCircleTex(int size, float innerFrac, float outerFrac, Color32 rgb)
        {
            var tex = new Texture2D(size, size, TextureFormat.RGBA32, false);
            var cols = new Color32[size * size];
            float c = (size - 1) * 0.5f;
            float rMax = c - 1.0f;
            float aa = 1.5f;
            for (int y = 0; y < size; y++)
            {
                for (int x = 0; x < size; x++)
                {
                    float dx = x - c, dy = y - c;
                    float d = Mathf.Sqrt(dx * dx + dy * dy);
                    float rIn = rMax * innerFrac;
                    float rOut = rMax * outerFrac;
                    float aIn = innerFrac <= 0f ? 1f : Mathf.Clamp01((d - (rIn - aa)) / aa);
                    float aOut = Mathf.Clamp01((rOut + aa - d) / aa);
                    float a = Mathf.Clamp01(aIn * aOut);
                    cols[y * size + x] = new Color32(rgb.r, rgb.g, rgb.b, (byte)Mathf.RoundToInt(a * rgb.a));
                }
            }
            tex.SetPixels32(cols);
            tex.Apply();
            tex.wrapMode = TextureWrapMode.Clamp;
            tex.filterMode = FilterMode.Bilinear;
            return tex;
        }

        private static Texture2D MakeXboxStickBaseTex(int size)
        {
            var tex = new Texture2D(size, size, TextureFormat.RGBA32, false);
            var cols = new Color32[size * size];
            float c = (size - 1) * 0.5f;
            float rMax = c - 1.5f;
            float aa = 1.6f;
            for (int y = 0; y < size; y++)
            {
                for (int x = 0; x < size; x++)
                {
                    float dx = x - c, dy = y - c;
                    float d = Mathf.Sqrt(dx * dx + dy * dy);
                    float fillA = Mathf.Clamp01((rMax - d) / aa);
                    float ringA = Mathf.Clamp01((d - (rMax * 0.90f - aa)) / aa) * Mathf.Clamp01((rMax + aa - d) / aa);
                    bool onTick = ((Mathf.Abs(dx) < 2.0f && d > rMax * 0.70f && d < rMax * 0.86f)
                                || (Mathf.Abs(dy) < 2.0f && d > rMax * 0.70f && d < rMax * 0.86f));
                    float tickA = onTick ? 0.52f : 0f;
                    float r = 22f, g = 26f, b = 34f, a = fillA * 0.60f;
                    if (tickA > 0f)
                    {
                        r = Mathf.Lerp(r, 220f, tickA);
                        g = Mathf.Lerp(g, 228f, tickA);
                        b = Mathf.Lerp(b, 238f, tickA);
                        a = Mathf.Max(a, tickA);
                    }
                    if (ringA > 0f)
                    {
                        r = Mathf.Lerp(r, 204f, ringA);
                        g = Mathf.Lerp(g, 212f, ringA);
                        b = Mathf.Lerp(b, 224f, ringA);
                        a = Mathf.Max(a, ringA * 0.92f);
                    }
                    cols[y * size + x] = new Color32((byte)r, (byte)g, (byte)b, (byte)Mathf.RoundToInt(a * 255f));
                }
            }
            tex.SetPixels32(cols);
            tex.Apply();
            tex.wrapMode = TextureWrapMode.Clamp;
            tex.filterMode = FilterMode.Bilinear;
            return tex;
        }

        private static Texture2D MakeXboxStickKnobTex(int size)
        {
            var tex = new Texture2D(size, size, TextureFormat.RGBA32, false);
            var cols = new Color32[size * size];
            float c = (size - 1) * 0.5f;
            float rMax = c - 1.5f;
            float aa = 1.6f;
            for (int y = 0; y < size; y++)
            {
                for (int x = 0; x < size; x++)
                {
                    float dx = x - c, dy = y - c;
                    float d = Mathf.Sqrt(dx * dx + dy * dy);
                    float fillA = Mathf.Clamp01((rMax - d) / aa);
                    float rimA = Mathf.Clamp01((d - (rMax * 0.80f - aa)) / aa) * Mathf.Clamp01((rMax + aa - d) / aa);
                    float dome = Mathf.Clamp01(1f - d / Mathf.Max(1f, rMax));
                    float shade = 38f + dome * 28f;
                    float r = shade, g = shade + 5f, b = shade + 12f;
                    float a = fillA * 0.90f;
                    if (rimA > 0f)
                    {
                        r = Mathf.Lerp(r, 185f, rimA);
                        g = Mathf.Lerp(g, 195f, rimA);
                        b = Mathf.Lerp(b, 210f, rimA);
                        a = Mathf.Max(a, rimA * 0.95f);
                    }
                    cols[y * size + x] = new Color32((byte)r, (byte)g, (byte)b, (byte)Mathf.RoundToInt(a * 255f));
                }
            }
            tex.SetPixels32(cols);
            tex.Apply();
            tex.wrapMode = TextureWrapMode.Clamp;
            tex.filterMode = FilterMode.Bilinear;
            return tex;
        }

        private static Texture2D MakeXboxPillTex(int pw, int ph)
        {
            var tex = new Texture2D(pw, ph, TextureFormat.RGBA32, false);
            var cols = new Color32[pw * ph];
            float cr = ph * 0.42f;
            float halfW = pw * 0.5f - cr;
            float halfH = ph * 0.5f - cr;
            float cx = (pw - 1) * 0.5f;
            float cy = (ph - 1) * 0.5f;
            for (int y = 0; y < ph; y++)
            {
                for (int x = 0; x < pw; x++)
                {
                    float px = Mathf.Max(Mathf.Abs(x - cx) - halfW, 0f);
                    float py = Mathf.Max(Mathf.Abs(y - cy) - halfH, 0f);
                    float sdf = Mathf.Sqrt(px * px + py * py) - (cr - 1.5f);
                    float fillA = Mathf.Clamp01((-sdf) / 1.5f);
                    float borderA = Mathf.Clamp01(1f - Mathf.Abs(sdf + 1.5f) / 1.8f);
                    bool divider = (Mathf.Abs(x - cx) < 1.0f && y > ph * 0.22f && y < ph * 0.78f);
                    float r = 20f, g = 24f, b = 32f, a = fillA * 0.80f;
                    if (divider && fillA > 0.5f)
                    {
                        r = 165f; g = 175f; b = 190f; a = 0.60f;
                    }
                    if (borderA > 0f)
                    {
                        r = Mathf.Lerp(r, 178f, borderA);
                        g = Mathf.Lerp(g, 188f, borderA);
                        b = Mathf.Lerp(b, 202f, borderA);
                        a = Mathf.Max(a, borderA * 0.85f);
                    }
                    cols[y * pw + x] = new Color32((byte)r, (byte)g, (byte)b, (byte)Mathf.RoundToInt(a * 255f));
                }
            }
            tex.SetPixels32(cols);
            tex.Apply();
            tex.wrapMode = TextureWrapMode.Clamp;
            tex.filterMode = FilterMode.Bilinear;
            return tex;
        }

        private void EnsureGuiResources()
        {
            if (!_iconsLoaded)
            {
                _iconsLoaded = true;
                _stickBaseTex = LoadDrawableTexture("pad_stick_base");
                _stickKnobTex = LoadDrawableTexture("pad_stick_knob");
                _mapInvPlateTex = LoadDrawableTexture("pad_map_inv");
                _pausePlateTex = LoadDrawableTexture("pad_pause");
                _interactTex = LoadDrawableTexture("pad_interact");
                _runTex = LoadDrawableTexture("pad_run");
                _reloadTex = LoadDrawableTexture("pad_reload");
                _ammoReloadTex = LoadDrawableTexture("pad_ammo_reload");
                _shootTex = LoadDrawableTexture("pad_shoot");
                _lanternTex = LoadDrawableTexture("pad_lantern");

                if (_buttons != null)
                {
                    for (int i = 0; i < _buttons.Length; i++)
                    {
                        _buttons[i].IconTex = GetIconForName(_buttons[i].IconName);
                    }
                }
            }

            if (_circleTex == null) _circleTex = MakeCircleTex(64, 0f, 0.98f, new Color32(255, 255, 255, 180));
            if (_xboxCircleBgTex == null) _xboxCircleBgTex = MakeCircleTex(128, 0f, 0.97f, new Color32(20, 24, 32, 215));
            if (_xboxCircleRingTex == null) _xboxCircleRingTex = MakeCircleTex(128, 0.86f, 0.98f, new Color32(255, 255, 255, 255));
            if (_xboxPillBgTex == null) _xboxPillBgTex = MakeXboxPillTex(160, 72);
            if (_xboxStickBaseTex == null) _xboxStickBaseTex = MakeXboxStickBaseTex(128);
            if (_xboxStickKnobTex == null) _xboxStickKnobTex = MakeXboxStickKnobTex(96);

            if (_pillTex == null)
            {
                const int pw = 64, ph = 32;
                _pillTex = new Texture2D(pw, ph, TextureFormat.RGBA32, false);
                var cols = new Color32[pw * ph];
                for (int y = 0; y < ph; y++)
                {
                    for (int x = 0; x < pw; x++)
                    {
                        bool border = (x <= 2 || x >= pw - 3 || y <= 2 || y >= ph - 3);
                        cols[y * pw + x] = border
                            ? new Color32(180, 128, 72, 235)
                            : new Color32(30, 38, 46, 195);
                    }
                }
                _pillTex.SetPixels32(cols);
                _pillTex.Apply();
                _pillTex.wrapMode = TextureWrapMode.Clamp;
            }

            if (_labelStyle == null)
            {
                _labelStyle = new GUIStyle(GUI.skin.label)
                {
                    alignment = TextAnchor.MiddleCenter,
                    fontStyle = FontStyle.Bold,
                    normal = { textColor = new Color(0.95f, 0.84f, 0.62f, 1f) }
                };
            }
            if (_xboxLabelStyle == null)
            {
                _xboxLabelStyle = new GUIStyle(GUI.skin.label)
                {
                    alignment = TextAnchor.MiddleCenter,
                    fontStyle = FontStyle.Bold,
                    normal = { textColor = Color.white }
                };
            }
            if (_xboxPillLabelStyle == null)
            {
                _xboxPillLabelStyle = new GUIStyle(GUI.skin.label)
                {
                    alignment = TextAnchor.MiddleCenter,
                    fontStyle = FontStyle.Bold,
                    normal = { textColor = new Color(0.94f, 0.96f, 0.98f, 1f) }
                };
            }
        }

        private void DrawShadowedLabel(Rect rect, string text, GUIStyle style, Color color, int fontSize)
        {
            style.fontSize = fontSize;
            var prev = GUI.color;
            GUI.color = new Color(0f, 0f, 0f, color.a * 0.78f);
            style.normal.textColor = Color.white;
            GUI.Label(new Rect(rect.x, rect.y + 1.5f, rect.width, rect.height), text, style);
            GUI.color = new Color(color.r, color.g, color.b, color.a);
            GUI.Label(rect, text, style);
            GUI.color = prev;
        }

        private void OnGUI()
        {
            if (!_touchVisible || Event.current.type != EventType.Repaint) return;
            EnsureGuiResources();

            float w = Screen.width;
            float h = Screen.height;
            float minDim = Mathf.Min(w, h);
            bool xbox = (_touchStyle == 1);
            _labelStyle.fontSize = Mathf.Max(12, Mathf.RoundToInt(minDim * 0.022f));

            // Virtual analog stick
            Vector2 stickCenter = _stickFingerId != -1 ? _stickCenter : new Vector2(w * _stickNormPos.x, h * _stickNormPos.y);
            float stickR = minDim * _stickRadiusFrac;
            float stickAlpha = _stickFingerId != -1 ? 0.96f : (xbox ? 0.76f : 0.72f);
            GUI.color = new Color(1f, 1f, 1f, stickAlpha);
            Texture2D baseTex = xbox ? _xboxStickBaseTex : (_stickBaseTex != null ? _stickBaseTex : _circleTex);
            GUI.DrawTexture(new Rect(stickCenter.x - stickR, stickCenter.y - stickR, stickR * 2f, stickR * 2f), baseTex, ScaleMode.ScaleToFit);

            Vector2 knobPos = stickCenter + new Vector2(_stickValue.x, -_stickValue.y) * (stickR * 0.44f);
            float knobR = stickR * (xbox ? 0.43f : (_stickKnobTex != null ? 0.44f : 0.40f));
            Texture2D knobTex = xbox ? _xboxStickKnobTex : (_stickKnobTex != null ? _stickKnobTex : _circleTex);
            GUI.DrawTexture(new Rect(knobPos.x - knobR, knobPos.y - knobR, knobR * 2f, knobR * 2f), knobTex, ScaleMode.ScaleToFit);

            // Buttons & wide split plates
            for (int i = 0; i < _buttons.Length; i++)
            {
                ref TouchBtn btn = ref _buttons[i];

                // Draw each wide split plate once (when PlateHalf == 0)
                if (btn.PlateHalf == 0 && (xbox || btn.IconTex != null))
                {
                    float pw = btn.WidthFrac * minDim;
                    float ph = btn.HeightFrac * minDim;
                    Vector2 bc = new Vector2(btn.NormPos.x * w, btn.NormPos.y * h);
                    var fullRect = new Rect(bc.x - pw * 0.5f, bc.y - ph * 0.5f, pw, ph);
                    bool rightHeld = (i + 1 < _buttons.Length && _buttons[i + 1].PlateHalf == 1 && _buttons[i + 1].Held);
                    float a = (btn.Held || rightHeld) ? 1.0f : 0.78f;
                    GUI.color = new Color(1f, 1f, 1f, a);
                    if (xbox)
                    {
                        GUI.DrawTexture(fullRect, _xboxPillBgTex, ScaleMode.StretchToFill);
                        if (btn.Held)
                        {
                            GUI.color = new Color(0.55f, 0.85f, 1f, 0.20f);
                            GUI.DrawTexture(new Rect(fullRect.x, fullRect.y, fullRect.width * 0.5f, fullRect.height), Texture2D.whiteTexture);
                        }
                        else if (rightHeld)
                        {
                            GUI.color = new Color(0.55f, 0.85f, 1f, 0.20f);
                            GUI.DrawTexture(new Rect(fullRect.x + fullRect.width * 0.5f, fullRect.y, fullRect.width * 0.5f, fullRect.height), Texture2D.whiteTexture);
                        }
                        int pfs = Mathf.Max(11, Mathf.RoundToInt(ph * 0.34f));
                        Color tc = new Color(0.95f, 0.96f, 0.98f, a);
                        string rLbl = (i + 1 < _buttons.Length) ? _buttons[i + 1].Label : "";
                        DrawShadowedLabel(new Rect(fullRect.x, fullRect.y, fullRect.width * 0.5f, fullRect.height), btn.Label, _xboxPillLabelStyle, tc, pfs);
                        DrawShadowedLabel(new Rect(fullRect.x + fullRect.width * 0.5f, fullRect.y, fullRect.width * 0.5f, fullRect.height), rLbl, _xboxPillLabelStyle, tc, pfs);
                    }
                    else
                    {
                        GUI.DrawTexture(fullRect, btn.IconTex, ScaleMode.ScaleToFit);
                        if (btn.Held)
                        {
                            GUI.color = new Color(1f, 0.85f, 0.55f, 0.25f);
                            GUI.DrawTexture(new Rect(fullRect.x, fullRect.y, fullRect.width * 0.5f, fullRect.height), Texture2D.whiteTexture);
                        }
                        else if (rightHeld)
                        {
                            GUI.color = new Color(1f, 0.85f, 0.55f, 0.25f);
                            GUI.DrawTexture(new Rect(fullRect.x + fullRect.width * 0.5f, fullRect.y, fullRect.width * 0.5f, fullRect.height), Texture2D.whiteTexture);
                        }
                    }
                    continue;
                }
                if (btn.PlateHalf == 1 && (xbox || btn.IconTex != null))
                {
                    continue;
                }

                bool isAimActive = (btn.ActionId == 21 && _aimToggle);
                bool activeVisual = btn.Held || isAimActive;
                Rect rect = GetButtonDrawRect(btn, w, h, minDim);
                if (activeVisual)
                {
                    float expand = btn.Held ? 1.07f : 1.04f;
                    Vector2 center = rect.center;
                    rect = new Rect(center.x - rect.width * 0.5f * expand, center.y - rect.height * 0.5f * expand,
                                    rect.width * expand, rect.height * expand);
                }

                if (xbox)
                {
                    float a = activeVisual ? 1.0f : 0.80f;
                    Color ringCol = isAimActive && !btn.Held
                        ? new Color(1.0f, 0.78f, 0.28f, a)
                        : new Color(btn.XboxColor.r, btn.XboxColor.g, btn.XboxColor.b, a);
                    GUI.color = btn.Held ? new Color(1f, 1f, 1f, 1f) : new Color(1f, 1f, 1f, a);
                    GUI.DrawTexture(rect, _xboxCircleBgTex, ScaleMode.ScaleToFit);
                    GUI.color = ringCol;
                    GUI.DrawTexture(rect, _xboxCircleRingTex, ScaleMode.ScaleToFit);
                    string lbl = string.IsNullOrEmpty(btn.XboxLabel) ? btn.Label : btn.XboxLabel;
                    float rad = rect.width * 0.5f;
                    int fs = Mathf.Max(11, Mathf.RoundToInt(
                        lbl.Length <= 1 ? rad * 0.92f
                        : (lbl.Length == 2 ? rad * 0.68f
                        : (lbl.Length <= 3 ? rad * 0.52f : rad * 0.36f))));
                    Color txtCol = lbl.Length <= 1 ? ringCol : new Color(0.96f, 0.97f, 0.99f, a);
                    DrawShadowedLabel(rect, lbl, _xboxLabelStyle, txtCol, fs);
                }
                else if (btn.IconTex != null)
                {
                    float a = activeVisual ? 1.0f : 0.82f;
                    GUI.color = isAimActive && !btn.Held
                        ? new Color(1.0f, 0.82f, 0.62f, a)
                        : (btn.Held ? new Color(1.0f, 0.96f, 0.88f, a) : new Color(1f, 1f, 1f, a));
                    GUI.DrawTexture(rect, btn.IconTex, ScaleMode.ScaleToFit);
                }
                else
                {
                    // Remapped utility actions (MAP/INV/PAU) on a circular slot in Crow Country style
                    float a = activeVisual ? 1.0f : 0.78f;
                    Color crowAmber = new Color(0.94f, 0.66f, 0.25f, a);
                    GUI.color = new Color(1f, 1f, 1f, a);
                    GUI.DrawTexture(rect, btn.WidthFrac > 0f ? _pillTex : _xboxCircleBgTex, ScaleMode.ScaleToFit);
                    if (btn.WidthFrac <= 0f)
                    {
                        GUI.color = crowAmber;
                        GUI.DrawTexture(rect, _xboxCircleRingTex, ScaleMode.ScaleToFit);
                    }
                    int fs = Mathf.Max(11, Mathf.RoundToInt(rect.width * 0.25f));
                    DrawShadowedLabel(rect, btn.Label, _xboxLabelStyle, new Color(0.97f, 0.88f, 0.68f, a), fs);
                }
            }
            GUI.color = Color.white;
        }
    }
}
