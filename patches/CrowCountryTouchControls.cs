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

    [DefaultExecutionOrder(-1000)]
    public class CrowCountryTouchControls : MonoBehaviour
    {
        public enum TouchVisibilityMode { Auto = 0, Always = 1, Off = 2 }

        private const string CustomControllerTag = "AndroidPad";
        private const float StickDeadzone = 0.15f;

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

        private struct TouchBtn
        {
            public string Label;
            public int ActionId;
            public int SecondaryActionId;
            public Vector2 NormPos;
            public float RadiusFrac;
            public bool Held;
            public int FingerId;
        }

        private TouchBtn[] _buttons;
        private Texture2D _circleTex;
        private GUIStyle _labelStyle;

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

#if UNITY_ANDROID && !UNITY_EDITOR
        private AndroidJavaClass _juegoActivityClass;
#endif

        public Vector2 StickValue => _stickValue;

        private void Awake()
        {
            RefreshPrefs();
            InitButtons();
            InitJavaBridge();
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
#if UNITY_ANDROID && !UNITY_EDITOR
            if (_juegoActivityClass != null)
            {
                _juegoActivityClass.Dispose();
                _juegoActivityClass = null;
            }
#endif
        }

        public void RefreshPrefs()
        {
            _mode = (TouchVisibilityMode)AndroidPortBootstrap.ReadLauncherInt("PC_TouchMode", PlayerPrefs.GetInt("PC_TouchMode", 0));
            RefreshGamepadPresence();
            if (_mode == TouchVisibilityMode.Always) _touchVisible = true;
            else if (_mode == TouchVisibilityMode.Off && _hasPhysicalGamepad) _touchVisible = false;
        }

        private void InitButtons()
        {
            _buttons = new TouchBtn[]
            {
                new TouchBtn { Label = "A",     ActionId = 2,  SecondaryActionId = -1, NormPos = new Vector2(0.86f, 0.80f), RadiusFrac = 0.065f, FingerId = -1 },
                new TouchBtn { Label = "B",     ActionId = 4,  SecondaryActionId = -1, NormPos = new Vector2(0.93f, 0.67f), RadiusFrac = 0.060f, FingerId = -1 },
                new TouchBtn { Label = "X",     ActionId = 3,  SecondaryActionId = 22, NormPos = new Vector2(0.79f, 0.67f), RadiusFrac = 0.060f, FingerId = -1 },
                new TouchBtn { Label = "Y",     ActionId = 0,  SecondaryActionId = -1, NormPos = new Vector2(0.86f, 0.54f), RadiusFrac = 0.060f, FingerId = -1 },
                new TouchBtn { Label = "AIM",   ActionId = 8,  SecondaryActionId = 21, NormPos = new Vector2(0.10f, 0.24f), RadiusFrac = 0.060f, FingerId = -1 },
                new TouchBtn { Label = "FIRE",  ActionId = 7,  SecondaryActionId = 20, NormPos = new Vector2(0.90f, 0.24f), RadiusFrac = 0.065f, FingerId = -1 },
                new TouchBtn { Label = "CAM-",  ActionId = 10, SecondaryActionId = -1, NormPos = new Vector2(0.20f, 0.16f), RadiusFrac = 0.050f, FingerId = -1 },
                new TouchBtn { Label = "CAM+",  ActionId = 9,  SecondaryActionId = -1, NormPos = new Vector2(0.80f, 0.16f), RadiusFrac = 0.050f, FingerId = -1 },
                new TouchBtn { Label = "MAP",   ActionId = 6,  SecondaryActionId = -1, NormPos = new Vector2(0.42f, 0.08f), RadiusFrac = 0.045f, FingerId = -1 },
                new TouchBtn { Label = "PAUSE", ActionId = 5,  SecondaryActionId = -1, NormPos = new Vector2(0.58f, 0.08f), RadiusFrac = 0.045f, FingerId = -1 },
            };
        }

        private void InitJavaBridge()
        {
#if UNITY_ANDROID && !UNITY_EDITOR
            try
            {
                _juegoActivityClass = new AndroidJavaClass("es.kbretro.paiscoronario.JuegoActivity");
            }
            catch (Exception)
            {
                _juegoActivityClass = null;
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

        private static float ApplyDeadzone(float v)
        {
            return Mathf.Abs(v) < StickDeadzone ? 0f : Mathf.Clamp(v, -1f, 1f);
        }

        private bool IsTouchActionHeld(int actionId)
        {
            if (_buttons == null) return false;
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
            bool pPadActivo = false;
            float pLX = 0f, pLY = 0f, pRX = 0f, pRY = 0f, pHX = 0f, pHY = 0f, pL2 = 0f, pR2 = 0f;
#if UNITY_ANDROID && !UNITY_EDITOR
            if (_juegoActivityClass != null)
            {
                try
                {
                    pPadActivo = _juegoActivityClass.GetStatic<bool>("padActivo");
                    pButtons = _juegoActivityClass.GetStatic<int>("padButtons");
                    pLX = _juegoActivityClass.GetStatic<float>("padLX");
                    pLY = _juegoActivityClass.GetStatic<float>("padLY");
                    pRX = _juegoActivityClass.GetStatic<float>("padRX");
                    pRY = _juegoActivityClass.GetStatic<float>("padRY");
                    pHX = _juegoActivityClass.GetStatic<float>("padHatX");
                    pHY = _juegoActivityClass.GetStatic<float>("padHatY");
                    pL2 = _juegoActivityClass.GetStatic<float>("padL2");
                    pR2 = _juegoActivityClass.GetStatic<float>("padR2");
                }
                catch (Exception) { }
            }
#endif
            AndroidInputBridge.PreferAndroidPad = pPadActivo;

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

            float lx = ApplyDeadzone(pLX);
            float ly = ApplyDeadzone(-pLY);
            float rx = ApplyDeadzone(pRX);
            float ry = ApplyDeadzone(-pRY);

            if (_stickFingerId != -1 || _stickValue.sqrMagnitude > 0.0001f)
            {
                lx = _stickValue.x;
                ly = _stickValue.y;
            }

            float dx = ApplyDeadzone(pHX);
            float dy = ApplyDeadzone(-pHY);
            if ((pButtons & BIT_DPAD_RIGHT) != 0) dx = 1f;
            else if ((pButtons & BIT_DPAD_LEFT) != 0) dx = -1f;
            if ((pButtons & BIT_DPAD_UP) != 0) dy = 1f;
            else if ((pButtons & BIT_DPAD_DOWN) != 0) dy = -1f;

            // Fall back DPAD to LX/LY when D-pad is neutral so left stick and touch stick also navigate menus
            if (Mathf.Approximately(dx, 0f)) dx = lx;
            if (Mathf.Approximately(dy, 0f)) dy = ly;

            bool bA = (pButtons & BIT_A) != 0 || jA;
            bool bB = (pButtons & BIT_B) != 0 || jB;
            bool bX = (pButtons & BIT_X) != 0 || jX;
            bool bY = (pButtons & BIT_Y) != 0 || jY;
            bool bL1 = (pButtons & BIT_L1) != 0 || jL1;
            bool bR1 = (pButtons & BIT_R1) != 0 || jR1;
            bool bL2 = (pButtons & BIT_L2) != 0 || pL2 > 0.35f;
            bool bR2 = (pButtons & BIT_R2) != 0 || pR2 > 0.35f;

            // Respect device button letters matching Crow Country's official icon sheets:
            // Xbox (2) / PS (0): Down=A/×, Right=B/○, Left=X/□, Up=Y/△
            // Nintendo (4):      Down=A,   Right=B,   Left=Y,   Up=X
            bool isNintendoLayout = (AndroidPortBootstrap.GetTargetControlMode() == 4);
            bool upBtn = isNintendoLayout ? bX : bY;
            bool leftBtn = isNintendoLayout ? bY : bX;

            _frameAxes[0] = lx;
            _frameAxes[1] = ly;
            _frameAxes[2] = rx;
            _frameAxes[3] = ry;
            _frameAxes[4] = dx;
            _frameAxes[5] = dy;

            _frameButtons[0] = upBtn || IsTouchActionHeld(0);                                  // Up Button
            _frameButtons[1] = bA || IsTouchActionHeld(2);                                     // Down Button (Confirm)
            _frameButtons[2] = leftBtn || IsTouchActionHeld(3);                                // Left Button (Reload/Action)
            _frameButtons[3] = bB || IsTouchActionHeld(4);                                     // Right Button (Cancel)
            _frameButtons[4] = (pButtons & BIT_START) != 0 || jStart || IsTouchActionHeld(5);  // Start Button
            _frameButtons[5] = (pButtons & BIT_SELECT) != 0 || jSelect || IsTouchActionHeld(6);// Middle Button
            _frameButtons[6] = bR1 || IsTouchActionHeld(7);                                    // R Button
            _frameButtons[7] = bL1 || IsTouchActionHeld(8);                                    // L Button
            _frameButtons[8] = bR2 || IsTouchActionHeld(9);                                    // R2 Button
            _frameButtons[9] = bL2 || IsTouchActionHeld(10);                                   // L2 Button
            _frameButtons[10] = (pButtons & BIT_L3) != 0 || jL3;                               // L3
            _frameButtons[11] = (pButtons & BIT_R3) != 0 || jR3;                               // R3
            _frameButtons[12] = bR1 || bR2 || IsTouchActionHeld(20);                           // Combat Shoot
            _frameButtons[13] = bL1 || bL2 || IsTouchActionHeld(21);                           // Combat Raise
            _frameButtons[14] = leftBtn || IsTouchActionHeld(22);                              // Combat Reload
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
                if (_setAxisValueMethod != null)
                {
                    for (int i = 0; i < _frameAxes.Length; i++)
                    {
                        _setAxisValueMethod.Invoke(_customController, new object[] { i, _frameAxes[i] });
                    }
                }

                if (_setButtonValueMethod != null)
                {
                    // Button indices match RewiredAndroidSceneProcessor.ButtonActionIds
                    for (int i = 0; i < _frameButtons.Length; i++)
                    {
                        _setButtonValueMethod.Invoke(_customController, new object[] { i, _frameButtons[i] });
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
            if (!_rewiredSubscribed)
            {
                TrySubscribeRewired();
            }

            if (Time.unscaledTime >= _nextJoystickPollTime)
            {
                _nextJoystickPollTime = Time.unscaledTime + 0.5f;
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

        private void ProcessTouches()
        {
            float w = Screen.width;
            float h = Screen.height;
            float minDim = Mathf.Min(w, h);

            Vector2 stickDefault = new Vector2(w * 0.14f, h * 0.72f);
            float stickRadius = minDim * 0.13f;

            if (!_touchVisible)
            {
                _stickFingerId = -1;
                _stickValue = Vector2.zero;
                for (int i = 0; i < _buttons.Length; i++)
                {
                    _buttons[i].Held = false;
                    _buttons[i].FingerId = -1;
                }
                return;
            }

            bool stickSeen = false;
            var btnSeen = new bool[_buttons.Length];

            for (int t = 0; t < Input.touchCount; t++)
            {
                Touch touch = Input.GetTouch(t);
                Vector2 guiPos = new Vector2(touch.position.x, h - touch.position.y);

                if (touch.phase == TouchPhase.Began)
                {
                    bool claimed = false;
                    for (int i = 0; i < _buttons.Length; i++)
                    {
                        Vector2 bCenter = new Vector2(_buttons[i].NormPos.x * w, _buttons[i].NormPos.y * h);
                        float bRad = _buttons[i].RadiusFrac * minDim;
                        if (_buttons[i].FingerId == -1 && Vector2.Distance(guiPos, bCenter) <= bRad * 1.15f)
                        {
                            _buttons[i].FingerId = touch.fingerId;
                            _buttons[i].Held = true;
                            btnSeen[i] = true;
                            claimed = true;
                            break;
                        }
                    }
                    if (!claimed && _stickFingerId == -1 && Vector2.Distance(guiPos, stickDefault) <= stickRadius * 1.15f)
                    {
                        _stickFingerId = touch.fingerId;
                        _stickCenter = stickDefault;
                        stickSeen = true;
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
                    for (int i = 0; i < _buttons.Length; i++)
                    {
                        if (_buttons[i].FingerId == touch.fingerId)
                        {
                            btnSeen[i] = true;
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
            for (int i = 0; i < _buttons.Length; i++)
            {
                if (!btnSeen[i])
                {
                    _buttons[i].FingerId = -1;
                    _buttons[i].Held = false;
                }
            }
        }

        private void EnsureGuiResources()
        {
            if (_circleTex == null)
            {
                const int size = 64;
                _circleTex = new Texture2D(size, size, TextureFormat.RGBA32, false);
                var cols = new Color32[size * size];
                float c = (size - 1) * 0.5f;
                float r2 = c * c;
                for (int y = 0; y < size; y++)
                {
                    for (int x = 0; x < size; x++)
                    {
                        float dx = x - c, dy = y - c;
                        float d2 = dx * dx + dy * dy;
                        byte a = (d2 <= r2) ? (byte)(d2 >= r2 * 0.78f ? 220 : 120) : (byte)0;
                        cols[y * size + x] = new Color32(255, 255, 255, a);
                    }
                }
                _circleTex.SetPixels32(cols);
                _circleTex.Apply();
            }
            if (_labelStyle == null)
            {
                _labelStyle = new GUIStyle(GUI.skin.label)
                {
                    alignment = TextAnchor.MiddleCenter,
                    fontStyle = FontStyle.Bold,
                    normal = { textColor = Color.white }
                };
            }
        }

        private void OnGUI()
        {
            if (!_touchVisible) return;
            EnsureGuiResources();

            float w = Screen.width;
            float h = Screen.height;
            float minDim = Mathf.Min(w, h);
            _labelStyle.fontSize = Mathf.Max(14, Mathf.RoundToInt(minDim * 0.028f));

            Vector2 stickCenter = _stickFingerId != -1 ? _stickCenter : new Vector2(w * 0.14f, h * 0.72f);
            float stickR = minDim * 0.13f;
            GUI.color = new Color(1f, 1f, 1f, _stickFingerId != -1 ? 0.85f : 0.28f);
            GUI.DrawTexture(new Rect(stickCenter.x - stickR, stickCenter.y - stickR, stickR * 2f, stickR * 2f), _circleTex);

            Vector2 knobPos = stickCenter + new Vector2(_stickValue.x, -_stickValue.y) * (stickR * 0.55f);
            float knobR = stickR * 0.42f;
            GUI.DrawTexture(new Rect(knobPos.x - knobR, knobPos.y - knobR, knobR * 2f, knobR * 2f), _circleTex);

            for (int i = 0; i < _buttons.Length; i++)
            {
                Vector2 bc = new Vector2(_buttons[i].NormPos.x * w, _buttons[i].NormPos.y * h);
                float br = _buttons[i].RadiusFrac * minDim;
                GUI.color = new Color(1f, 1f, 1f, _buttons[i].Held ? 1.0f : 0.28f);
                var rect = new Rect(bc.x - br, bc.y - br, br * 2f, br * 2f);
                GUI.DrawTexture(rect, _circleTex);
                GUI.Label(rect, _buttons[i].Label, _labelStyle);
            }
            GUI.color = Color.white;
        }
    }
}
