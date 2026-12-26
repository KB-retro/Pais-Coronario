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

        private readonly Dictionary<string, float> _floatMaxCache = new Dictionary<string, float>(StringComparer.OrdinalIgnoreCase);
        private readonly Dictionary<string, int> _intMaxCache = new Dictionary<string, int>(StringComparer.OrdinalIgnoreCase);
        private readonly Dictionary<string, float> _frozenTimers = new Dictionary<string, float>(StringComparer.OrdinalIgnoreCase);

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
            _frozenTimers.Clear();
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

            if (!_freezeTimer) _frozenTimers.Clear();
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
                            float val = (float)_floatValProp.GetValue(v, null);

                            if (_godMode && IsHealthName(name))
                            {
                                if (!_floatMaxCache.TryGetValue(name, out float maxVal) || val > maxVal)
                                {
                                    maxVal = Mathf.Max(val, 100f);
                                    _floatMaxCache[name] = maxVal;
                                }
                                if (val < maxVal) _floatValProp.SetValue(v, maxVal, null);
                            }
                            else if (_infiniteAmmo && IsAmmoName(name))
                            {
                                if (!_floatMaxCache.TryGetValue(name, out float maxAmmo) || val > maxAmmo)
                                {
                                    maxAmmo = Mathf.Max(val, 99f);
                                    _floatMaxCache[name] = maxAmmo;
                                }
                                if (val < maxAmmo) _floatValProp.SetValue(v, maxAmmo, null);
                            }
                            else if (_freezeTimer && IsTimerName(name))
                            {
                                if (!_frozenTimers.TryGetValue(name, out float frozen))
                                {
                                    _frozenTimers[name] = val;
                                }
                                else if (Mathf.Abs(val - frozen) > 0.01f)
                                {
                                    _floatValProp.SetValue(v, frozen, null);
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

                            if (_godMode && IsHealthName(name))
                            {
                                if (!_intMaxCache.TryGetValue(name, out int maxVal) || val > maxVal)
                                {
                                    maxVal = Mathf.Max(val, 100);
                                    _intMaxCache[name] = maxVal;
                                }
                                if (val < maxVal) _intValProp.SetValue(v, maxVal, null);
                            }
                            else if (_infiniteAmmo && IsAmmoName(name))
                            {
                                if (!_intMaxCache.TryGetValue(name, out int maxAmmo) || val > maxAmmo)
                                {
                                    maxAmmo = Mathf.Max(val, 99);
                                    _intMaxCache[name] = maxAmmo;
                                }
                                if (val < maxAmmo) _intValProp.SetValue(v, maxAmmo, null);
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

                            if (_godMode && ContainsAny(name, "invinc", "godmode", "nodamage", "immortal"))
                            {
                                _boolValProp.SetValue(v, true, null);
                            }
                            else if (_infiniteAmmo && ContainsAny(name, "infiniteammo", "unlimitedammo", "infammo"))
                            {
                                _boolValProp.SetValue(v, true, null);
                            }
                            else if (_unlockAll && ContainsAny(name, "unlock", "bonus", "cheat", "allweapons", "medals"))
                            {
                                _boolValProp.SetValue(v, true, null);
                            }
                        }
                    }
                }
            }
            catch (Exception) { }
        }

        private static bool IsHealthName(string name) =>
            ContainsAny(name, "health", "playerhp", "currenthp", "mara_hp", "vida", "salud");

        private static bool IsAmmoName(string name) =>
            ContainsAny(name, "ammo", "bullet", "shell", "magnum", "shotgun", "flame", "grenade", "medkit", "clip");

        private static bool IsTimerName(string name) =>
            ContainsAny(name, "playtime", "gametime", "speedrun", "timer", "elapsed");

        private static bool ContainsAny(string src, params string[] terms)
        {
            for (int i = 0; i < terms.Length; i++)
            {
                if (src.IndexOf(terms[i], StringComparison.OrdinalIgnoreCase) >= 0)
                    return true;
            }
            return false;
        }
    }
}
