using System;
using System.Collections;
using System.Collections.Generic;
using System.Reflection;
using UnityEngine;
using UnityEngine.SceneManagement;

namespace PaisCoronario.AndroidPort
{
    /// <summary>
    /// Motor de trucos inspirado en Ferrari-Chic y los desbloqueables de Crow Country (Steam):
    /// - Salud infinita (Modo Dios)
    /// - Munición infinita
    /// - Reloj congelado (Rango S fácil)
    /// - Linterna potente / Sin oscuridad
    /// - Desbloquear extras
    /// - Velocidad del juego (0.5x .. 2.0x)
    /// Usa reflexión sobre PlayMaker FsmVariables.GlobalVariables para compilar sin dependencias externas.
    /// </summary>
    public class CrowCountryCheats : MonoBehaviour
    {
        private static readonly float[] SpeedValues = { 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f };

        private bool _godMode;
        private bool _infiniteAmmo;
        private bool _freezeTimer;
        private bool _fullBright;
        private bool _unlockAll;
        private int _speedIdx = 2;

        // PlayMaker reflection cache
        private bool _pmChecked;
        private PropertyInfo _globalVarsProp;
        private PropertyInfo _floatVarsProp;
        private PropertyInfo _intVarsProp;
        private PropertyInfo _boolVarsProp;
        private PropertyInfo _varNameProp;
        private PropertyInfo _floatValProp;
        private PropertyInfo _intValProp;
        private PropertyInfo _boolValProp;

        private readonly Dictionary<string, int> _intMaxLookup = new Dictionary<string, int>(StringComparer.OrdinalIgnoreCase);
        private readonly Dictionary<string, float> _floatMaxLookup = new Dictionary<string, float>(StringComparer.OrdinalIgnoreCase);

        private static readonly HashSet<string> ExactAmmoNames = new HashSet<string>(StringComparer.OrdinalIgnoreCase)
        {
            "Ammo in Clip", "Ammo in Box", "Handgun Ammo",
            "Shotgun in Clip", "Shotgun in Box", "Shotgun Ammo",
            "Magnum in Clip", "Magnum in Box", "Magnum Ammo",
            "Flame in Clip", "Flame in Box",
            "Grenades"
        };

        private static readonly HashSet<string> ExactRankCounterNames = new HashSet<string>(StringComparer.OrdinalIgnoreCase)
        {
            "Heals Used", "Deaths", "Saves Count"
        };

        private static readonly HashSet<string> ExactUnlockBoolNames = new HashSet<string>(StringComparer.OrdinalIgnoreCase)
        {
            "BonusItem1", "BonusItem2", "BonusItem3",
            "Crow Hat", "Crow Hat Ever",
            "SecretCostume", "SecretMap",
            "Handgun Laser", "Shotgun Laser", "Magnum Laser"
        };

        // FullBright backup
        private bool _ambientSaved;
        private Color _origAmbientLight;
        private float _origAmbientIntensity;

        private float _nextScanTime;

        private void Awake()
        {
            RefreshPrefs();
            SceneManager.sceneLoaded += OnSceneLoaded;
        }

        private void OnDestroy()
        {
            SceneManager.sceneLoaded -= OnSceneLoaded;
            RestoreAmbient();
        }

        private void OnSceneLoaded(Scene scene, LoadSceneMode mode)
        {
            _ambientSaved = false;
            ApplySpeed();
            ApplyFullBright();
        }

        public void RefreshPrefs()
        {
            _godMode = AndroidPortBootstrap.ReadLauncherBool("PC_Cheat_GodMode", false);
            _infiniteAmmo = AndroidPortBootstrap.ReadLauncherBool("PC_Cheat_InfiniteAmmo", false);
            _freezeTimer = AndroidPortBootstrap.ReadLauncherBool("PC_Cheat_FreezeTimer", false);
            _fullBright = AndroidPortBootstrap.ReadLauncherBool("PC_Cheat_FullBright", false);
            _unlockAll = AndroidPortBootstrap.ReadLauncherBool("PC_Cheat_UnlockAll", false);
            _speedIdx = Mathf.Clamp(AndroidPortBootstrap.ReadLauncherInt("PC_Cheat_Speed", 2), 0, SpeedValues.Length - 1);

            ApplySpeed();
            ApplyFullBright();
        }

        private void Update()
        {
            ApplySpeed();

            if (!_godMode && !_infiniteAmmo && !_freezeTimer && !_unlockAll)
                return;

            if (Time.realtimeSinceStartup < _nextScanTime)
                return;

            _nextScanTime = Time.realtimeSinceStartup + 0.2f;
            ApplyPlayMakerCheats();
        }

        private void ApplySpeed()
        {
            float target = SpeedValues[_speedIdx];
            // Solo modificar timeScale si el juego no está pausado (timeScale > 0)
            if (Time.timeScale > 0.001f && Mathf.Abs(Time.timeScale - target) > 0.005f)
            {
                Time.timeScale = target;
            }
        }

        private void ApplyFullBright()
        {
            if (_fullBright)
            {
                if (!_ambientSaved)
                {
                    _origAmbientLight = RenderSettings.ambientLight;
                    _origAmbientIntensity = RenderSettings.ambientIntensity;
                    _ambientSaved = true;
                }
                RenderSettings.ambientLight = new Color(0.72f, 0.75f, 0.80f, 1f);
                RenderSettings.ambientIntensity = 1.65f;
            }
            else
            {
                RestoreAmbient();
            }
        }

        private void RestoreAmbient()
        {
            if (_ambientSaved)
            {
                RenderSettings.ambientLight = _origAmbientLight;
                RenderSettings.ambientIntensity = _origAmbientIntensity;
                _ambientSaved = false;
            }
        }

        private bool EnsurePlayMakerReflection()
        {
            if (_pmChecked) return _globalVarsProp != null;
            _pmChecked = true;
            try
            {
                Type fsmVarsType = Type.GetType("HutongGames.PlayMaker.FsmVariables, PlayMaker");
                if (fsmVarsType == null)
                {
                    foreach (Assembly asm in AppDomain.CurrentDomain.GetAssemblies())
                    {
                        fsmVarsType = asm.GetType("HutongGames.PlayMaker.FsmVariables");
                        if (fsmVarsType != null) break;
                    }
                }
                if (fsmVarsType == null) return false;

                _globalVarsProp = fsmVarsType.GetProperty("GlobalVariables", BindingFlags.Public | BindingFlags.Static);
                _floatVarsProp = fsmVarsType.GetProperty("FloatVariables", BindingFlags.Public | BindingFlags.Instance);
                _intVarsProp = fsmVarsType.GetProperty("IntVariables", BindingFlags.Public | BindingFlags.Instance);
                _boolVarsProp = fsmVarsType.GetProperty("BoolVariables", BindingFlags.Public | BindingFlags.Instance);

                Type namedVarType = Type.GetType("HutongGames.PlayMaker.NamedVariable, PlayMaker");
                if (namedVarType != null)
                    _varNameProp = namedVarType.GetProperty("Name", BindingFlags.Public | BindingFlags.Instance);

                Type fsmFloatType = Type.GetType("HutongGames.PlayMaker.FsmFloat, PlayMaker");
                Type fsmIntType = Type.GetType("HutongGames.PlayMaker.FsmInt, PlayMaker");
                Type fsmBoolType = Type.GetType("HutongGames.PlayMaker.FsmBool, PlayMaker");

                if (fsmFloatType != null)
                {
                    _floatValProp = fsmFloatType.GetProperty("Value", BindingFlags.Public | BindingFlags.Instance);
                    if (_varNameProp == null) _varNameProp = fsmFloatType.GetProperty("Name", BindingFlags.Public | BindingFlags.Instance);
                }
                if (fsmIntType != null)
                    _intValProp = fsmIntType.GetProperty("Value", BindingFlags.Public | BindingFlags.Instance);
                if (fsmBoolType != null)
                    _boolValProp = fsmBoolType.GetProperty("Value", BindingFlags.Public | BindingFlags.Instance);

                return _globalVarsProp != null && _varNameProp != null;
            }
            catch (Exception)
            {
                _globalVarsProp = null;
                return false;
            }
        }

        private void ApplyPlayMakerCheats()
        {
            if (!EnsurePlayMakerReflection()) return;
            try
            {
                object globals = _globalVarsProp.GetValue(null, null);
                if (globals == null) return;

                _floatMaxLookup.Clear();
                _intMaxLookup.Clear();

                if (_floatVarsProp != null && _floatValProp != null)
                {
                    var floats = _floatVarsProp.GetValue(globals, null) as IEnumerable;
                    if (floats != null)
                    {
                        foreach (object v in floats)
                        {
                            if (v == null) continue;
                            string name = _varNameProp.GetValue(v, null) as string;
                            if (string.IsNullOrEmpty(name)) continue;
                            if (string.Equals(name, "MAX Health", StringComparison.OrdinalIgnoreCase))
                            {
                                float mhVal = (float)_floatValProp.GetValue(v, null);
                                if (mhVal > 0f) _floatMaxLookup["Health"] = mhVal;
                            }
                            else if (name.EndsWith(" MAX", StringComparison.OrdinalIgnoreCase))
                            {
                                _floatMaxLookup[name.Substring(0, name.Length - 4)] = (float)_floatValProp.GetValue(v, null);
                            }
                        }

                        foreach (object v in floats)
                        {
                            if (v == null) continue;
                            string name = _varNameProp.GetValue(v, null) as string;
                            if (string.IsNullOrEmpty(name)) continue;
                            float val = (float)_floatValProp.GetValue(v, null);

                            if (_godMode && string.Equals(name, "Health", StringComparison.OrdinalIgnoreCase))
                            {
                                float maxHp = _floatMaxLookup.TryGetValue("Health", out float mh) && mh > 0f ? mh : 100f;
                                if (val < maxHp) _floatValProp.SetValue(v, maxHp, null);
                            }
                            else if (_infiniteAmmo && ExactAmmoNames.Contains(name))
                            {
                                if (_floatMaxLookup.TryGetValue(name, out float cap) && cap > 0f && val < cap)
                                {
                                    _floatValProp.SetValue(v, cap, null);
                                }
                            }
                        }
                    }
                }

                if (_intVarsProp != null && _intValProp != null)
                {
                    var ints = _intVarsProp.GetValue(globals, null) as IEnumerable;
                    if (ints != null)
                    {
                        foreach (object v in ints)
                        {
                            if (v == null) continue;
                            string name = _varNameProp.GetValue(v, null) as string;
                            if (string.IsNullOrEmpty(name)) continue;
                            int val = (int)_intValProp.GetValue(v, null);
                            if (string.Equals(name, "MAX Health", StringComparison.OrdinalIgnoreCase) && val > 0)
                            {
                                _intMaxLookup["Health"] = val;
                            }
                            else if (name.EndsWith(" MAX", StringComparison.OrdinalIgnoreCase))
                            {
                                _intMaxLookup[name.Substring(0, name.Length - 4)] = val;
                            }
                        }

                        foreach (object v in ints)
                        {
                            if (v == null) continue;
                            string name = _varNameProp.GetValue(v, null) as string;
                            if (string.IsNullOrEmpty(name)) continue;
                            int val = (int)_intValProp.GetValue(v, null);

                            if (_godMode && string.Equals(name, "Health", StringComparison.OrdinalIgnoreCase))
                            {
                                int maxHp = _intMaxLookup.TryGetValue("Health", out int mh) && mh > 0 ? mh : 100;
                                if (val < maxHp) _intValProp.SetValue(v, maxHp, null);
                            }
                            else if (_infiniteAmmo && ExactAmmoNames.Contains(name))
                            {
                                if (_intMaxLookup.TryGetValue(name, out int cap) && cap > 0 && val < cap)
                                {
                                    _intValProp.SetValue(v, cap, null);
                                }
                            }
                            else if (_freezeTimer && ExactRankCounterNames.Contains(name) && val != 0)
                            {
                                _intValProp.SetValue(v, 0, null);
                            }
                        }
                    }
                }

                if (_boolVarsProp != null && _boolValProp != null)
                {
                    var bools = _boolVarsProp.GetValue(globals, null) as IEnumerable;
                    if (bools != null)
                    {
                        foreach (object v in bools)
                        {
                            if (v == null) continue;
                            string name = _varNameProp.GetValue(v, null) as string;
                            if (string.IsNullOrEmpty(name)) continue;

                            if (_godMode && string.Equals(name, "InfiniteHealth", StringComparison.OrdinalIgnoreCase))
                            {
                                _boolValProp.SetValue(v, true, null);
                            }
                            else if (_unlockAll && ExactUnlockBoolNames.Contains(name))
                            {
                                _boolValProp.SetValue(v, true, null);
                            }
                        }
                    }
                }
            }
            catch (Exception) { }
        }
    }
}
