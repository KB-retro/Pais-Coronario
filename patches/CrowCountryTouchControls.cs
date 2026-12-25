using System;
using UnityEngine;

namespace PaisCoronario.AndroidPort
{
    public class CrowCountryTouchControls : MonoBehaviour
    {
        public enum TouchVisibilityMode { Auto = 0, Always = 1, Off = 2 }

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

        public Vector2 StickValue => _stickValue;

        private void Awake()
        {
            _mode = (TouchVisibilityMode)AndroidPortBootstrap.ReadLauncherInt("PC_TouchMode", PlayerPrefs.GetInt("PC_TouchMode", 0));
            InitButtons();
            RefreshGamepadPresence();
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
            }

            ProcessTouches();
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
