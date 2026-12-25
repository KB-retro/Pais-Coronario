using System;
using System.Collections.Generic;
using Rewired;
using UnityEngine;

namespace PaisCoronario.AndroidPort
{
    public class CrowCountryTouchControls : MonoBehaviour
    {
        public enum TouchVisibilityMode { Auto = 0, Always = 1, Off = 2 }

        private const string PrefModeKey = "PC_TouchMode";
        private TouchVisibilityMode _mode = TouchVisibilityMode.Auto;
        private bool _touchVisible = true;
        private bool _hasPhysicalGamepad;
        private float _nextJoystickPollTime;

        private CustomController _customController;
        private bool _rewiredBound;

        // Cached axis values for delta detection (L2/R2 rest at -1.0 on Android)
        private readonly Dictionary<int, float[]> _prevAxes = new Dictionary<int, float[]>();

        // Left virtual stick state
        private int _stickFingerId = -1;
        private Vector2 _stickCenter;
        private Vector2 _stickValue;

        // Button definitions
        private struct TouchBtn
        {
            public string Label;
            public int ElemIdx;
            public int SecondaryElemIdx;
            public Vector2 NormPos; // normalized screen pos (0..1)
            public float RadiusFrac; // fraction of min(W,H)
            public bool Held;
            public int FingerId;
        }

        private TouchBtn[] _buttons;
        private Texture2D _circleTex;
        private GUIStyle _labelStyle;

        // Element indices on CustomController
        private const int EL_LX = 0;
        private const int EL_LY = 1;
        private const int EL_RX = 2;
        private const int EL_RY = 3;
        private const int EL_UP = 4;      // Action 0: Up Button (Y)
        private const int EL_DOWN = 5;    // Action 2: Down Button (A)
        private const int EL_LEFT = 6;    // Action 3: Left Button (X)
        private const int EL_RIGHT = 7;   // Action 4: Right Button (B)
        private const int EL_START = 8;   // Action 5: Start Button
        private const int EL_SELECT = 9;  // Action 6: Middle Button
        private const int EL_R1 = 10;     // Action 7: R Button
        private const int EL_L1 = 11;     // Action 8: L Button
        private const int EL_R2 = 12;     // Action 9: R2 Button
        private const int EL_L2 = 13;     // Action 10: L2 Button
        private const int EL_SHOOT = 14;  // Action 20: Combat Shoot
        private const int EL_RAISE = 15;  // Action 21: Combat Raise
        private const int EL_RELOAD = 16; // Action 22: Combat Reload
        private const int EL_COUNT = 17;

        private void Awake()
        {
            _mode = (TouchVisibilityMode)PlayerPrefs.GetInt(PrefModeKey, 0);
            InitButtons();
            ReInput.InitializedEvent += OnRewiredInitialized;
            ReInput.ControllerConnectedEvent += OnControllerChanged;
            ReInput.ControllerDisconnectedEvent += OnControllerChanged;
            if (ReInput.isReady) OnRewiredInitialized();
        }

        private void OnDestroy()
        {
            ReInput.InitializedEvent -= OnRewiredInitialized;
            ReInput.ControllerConnectedEvent -= OnControllerChanged;
            ReInput.ControllerDisconnectedEvent -= OnControllerChanged;
        }

        private void InitButtons()
        {
            _buttons = new TouchBtn[]
            {
                new TouchBtn { Label = "A",     ElemIdx = EL_DOWN,   SecondaryElemIdx = -1,        NormPos = new Vector2(0.86f, 0.80f), RadiusFrac = 0.065f, FingerId = -1 },
                new TouchBtn { Label = "B",     ElemIdx = EL_RIGHT,  SecondaryElemIdx = -1,        NormPos = new Vector2(0.93f, 0.67f), RadiusFrac = 0.060f, FingerId = -1 },
                new TouchBtn { Label = "X",     ElemIdx = EL_LEFT,   SecondaryElemIdx = EL_RELOAD, NormPos = new Vector2(0.79f, 0.67f), RadiusFrac = 0.060f, FingerId = -1 },
                new TouchBtn { Label = "Y",     ElemIdx = EL_UP,     SecondaryElemIdx = -1,        NormPos = new Vector2(0.86f, 0.54f), RadiusFrac = 0.060f, FingerId = -1 },
                new TouchBtn { Label = "AIM",   ElemIdx = EL_L1,     SecondaryElemIdx = EL_RAISE,  NormPos = new Vector2(0.10f, 0.24f), RadiusFrac = 0.060f, FingerId = -1 },
                new TouchBtn { Label = "FIRE",  ElemIdx = EL_R1,     SecondaryElemIdx = EL_SHOOT,  NormPos = new Vector2(0.90f, 0.24f), RadiusFrac = 0.065f, FingerId = -1 },
                new TouchBtn { Label = "CAM-",  ElemIdx = EL_L2,     SecondaryElemIdx = -1,        NormPos = new Vector2(0.20f, 0.16f), RadiusFrac = 0.050f, FingerId = -1 },
                new TouchBtn { Label = "CAM+",  ElemIdx = EL_R2,     SecondaryElemIdx = -1,        NormPos = new Vector2(0.80f, 0.16f), RadiusFrac = 0.050f, FingerId = -1 },
                new TouchBtn { Label = "MAP",   ElemIdx = EL_SELECT, SecondaryElemIdx = -1,        NormPos = new Vector2(0.42f, 0.08f), RadiusFrac = 0.045f, FingerId = -1 },
                new TouchBtn { Label = "PAUSE", ElemIdx = EL_START,  SecondaryElemIdx = -1,        NormPos = new Vector2(0.58f, 0.08f), RadiusFrac = 0.045f, FingerId = -1 },
            };
        }

        private void OnControllerChanged(ControllerStatusChangedEventArgs args)
        {
            RefreshGamepadPresence();
        }

        private void OnRewiredInitialized()
        {
            if (_rewiredBound) return;
            try
            {
                _customController = ReInput.controllers.CreateCustomController(0, "PaisCoronario_Touch");
                if (_customController == null) return;
                // Add 4 axes + 13 buttons
                for (int i = 0; i < 4; i++) _customController.AddAxis("Axis" + i, new AxisCalibrationData(), new AxisRange());
                for (int i = 4; i < EL_COUNT; i++) _customController.AddButton("Btn" + i);

                var player = ReInput.players.GetPlayer(0);
                if (player != null)
                {
                    player.controllers.AddController(_customController, false);
                    var map = new CustomControllerMap(0, 0, 0);
                    BindAxis(map, EL_LX, 13);
                    BindAxis(map, EL_LY, 14);
                    BindAxis(map, EL_RX, 15);
                    BindAxis(map, EL_RY, 16);
                    BindBtn(map, EL_UP, 0);
                    BindBtn(map, EL_DOWN, 2);
                    BindBtn(map, EL_LEFT, 3);
                    BindBtn(map, EL_RIGHT, 4);
                    BindBtn(map, EL_START, 5);
                    BindBtn(map, EL_SELECT, 6);
                    BindBtn(map, EL_R1, 7);
                    BindBtn(map, EL_L1, 8);
                    BindBtn(map, EL_R2, 9);
                    BindBtn(map, EL_L2, 10);
                    BindBtn(map, EL_SHOOT, 20);
                    BindBtn(map, EL_RAISE, 21);
                    BindBtn(map, EL_RELOAD, 22);
                    player.controllers.maps.AddMap(_customController, map);
                    map.enabled = true;
                }
                _rewiredBound = true;
            }
            catch (Exception e)
            {
                Debug.LogWarning("[PaisCoronario] CustomController bind skipped: " + e.Message);
            }
            RefreshGamepadPresence();
        }

        private static void BindAxis(CustomControllerMap map, int elemIdx, int actionId)
        {
            map.CreateElementMap(actionId, Pole.Positive, elemIdx, ControllerElementType.Axis, AxisRange.Full, false);
        }

        private static void BindBtn(CustomControllerMap map, int elemIdx, int actionId)
        {
            map.CreateElementMap(actionId, Pole.Positive, elemIdx, ControllerElementType.Button, AxisRange.Positive, false);
        }

        private void RefreshGamepadPresence()
        {
            string[] names = Input.GetJoystickNames();
            bool any = false;
            if (names != null)
            {
                for (int i = 0; i < names.Length; i++)
                {
                    if (!string.IsNullOrEmpty(names[i])) { any = true; break; }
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
            if (Time.unscaledTime >= _nextJoystickPollTime)
            {
                _nextJoystickPollTime = Time.unscaledTime + 0.5f;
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
                else if (_hasPhysicalGamepad && DetectPhysicalGamepadActivity()) _touchVisible = false;
            }

            ProcessTouches();
            PushToRewired();
        }

        private bool DetectPhysicalGamepadActivity()
        {
            if (!ReInput.isReady) return false;
            for (int j = 0; j < ReInput.controllers.joystickCount; j++)
            {
                var joy = ReInput.controllers.Joysticks[j];
                if (joy.GetAnyButtonDown()) return true;
                int ac = joy.axisCount;
                if (!_prevAxes.TryGetValue(joy.id, out float[] prev) || prev.Length != ac)
                {
                    prev = new float[ac];
                    for (int a = 0; a < ac; a++) prev[a] = joy.GetAxisRaw(a);
                    _prevAxes[joy.id] = prev;
                    continue;
                }
                for (int a = 0; a < ac; a++)
                {
                    float v = joy.GetAxisRaw(a);
                    if (Mathf.Abs(v - prev[a]) > 0.18f)
                    {
                        prev[a] = v;
                        return true;
                    }
                    prev[a] = v;
                }
            }
            return false;
        }

        private void ProcessTouches()
        {
            float w = Screen.width;
            float h = Screen.height;
            float minDim = Mathf.Min(w, h);

            Vector2 stickDefault = new Vector2(w * 0.14f, h * 0.72f);
            float stickRadius = minDim * 0.13f;

            // Reset if touch vanished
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
                // Convert Input.touch (bottom-left) to GUI coords (top-left)
                Vector2 guiPos = new Vector2(touch.position.x, h - touch.position.y);

                if (touch.phase == TouchPhase.Began)
                {
                    // Check buttons first (strict circular hitbox)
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

        private void PushToRewired()
        {
            if (_customController == null) return;
            _customController.SetAxisValue(EL_LX, _stickValue.x);
            _customController.SetAxisValue(EL_LY, _stickValue.y);
            _customController.SetAxisValue(EL_RX, 0f);
            _customController.SetAxisValue(EL_RY, 0f);

            // Reset all button elements then set held ones
            for (int e = 4; e < EL_COUNT; e++) _customController.SetButtonValue(e, false);
            for (int i = 0; i < _buttons.Length; i++)
            {
                if (_buttons[i].Held)
                {
                    _customController.SetButtonValue(_buttons[i].ElemIdx, true);
                    if (_buttons[i].SecondaryElemIdx >= 0)
                        _customController.SetButtonValue(_buttons[i].SecondaryElemIdx, true);
                }
            }
            if (Input.GetKey(KeyCode.Escape))
            {
                _customController.SetButtonValue(EL_RIGHT, true);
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

            // Draw virtual stick
            Vector2 stickCenter = _stickFingerId != -1 ? _stickCenter : new Vector2(w * 0.14f, h * 0.72f);
            float stickR = minDim * 0.13f;
            GUI.color = new Color(1f, 1f, 1f, _stickFingerId != -1 ? 0.85f : 0.28f);
            GUI.DrawTexture(new Rect(stickCenter.x - stickR, stickCenter.y - stickR, stickR * 2f, stickR * 2f), _circleTex);

            Vector2 knobPos = stickCenter + new Vector2(_stickValue.x, -_stickValue.y) * (stickR * 0.55f);
            float knobR = stickR * 0.42f;
            GUI.DrawTexture(new Rect(knobPos.x - knobR, knobPos.y - knobR, knobR * 2f, knobR * 2f), _circleTex);

            // Draw buttons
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
