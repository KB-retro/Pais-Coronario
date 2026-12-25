using System;
using System.IO;
using UnityEngine;
using UnityEngine.SceneManagement;

namespace PaisCoronario.AndroidPort
{
    /// <summary>
    /// Escena Boot (índice 0): comprueba el manifiesto local, los datos importados vía SAF
    /// y carga la primera escena del juego si está incluida en el build.
    /// </summary>
    public class BootLoader : MonoBehaviour
    {
        private string _statusLine;
        private string _safUri = "";
        private int _targetFps = 60;
        private int _aspectMode;
        private GUIStyle _titleStyle;
        private GUIStyle _bodyStyle;
        private GUIStyle _btnStyle;

        [RuntimeInitializeOnLoadMethod(RuntimeInitializeLoadType.AfterSceneLoad)]
        private static void EnsureBootLoader()
        {
            Scene active = SceneManager.GetActiveScene();
            if (active.name == "Boot" && FindObjectOfType<BootLoader>() == null)
            {
                var go = new GameObject("PaisCoronario_BootLoader");
                go.AddComponent<BootLoader>();
            }
        }

        private void Start()
        {
            AndroidPortBootstrap.ApplyResponsiveAspect();

            if (SceneManager.sceneCountInBuildSettings > 1)
            {
                SceneManager.LoadScene(1);
                return;
            }

            _targetFps = AndroidPortBootstrap.ReadLauncherInt("PC_TargetFps", 60);
            _aspectMode = AndroidPortBootstrap.ReadLauncherInt("PC_AspectMode", 0);
            _safUri = ReadLauncherString("PC_SafTreeUri", "");
            int dataReady = ReadLauncherBool("PC_DataReady", false) ? 1 : 0;

            string manifestPath = Path.Combine(Application.streamingAssetsPath, "manifest.tsv");
            string aspectDesc = _aspectMode == 1 ? "Forzado 16:9" : (_aspectMode == 2 ? "Forzado 4:3" : "Auto 16:9 / 4:3");
            _statusLine =
                $"Versión: {Application.version}\n" +
                $"Resolución: {Screen.width}x{Screen.height} ({aspectDesc})\n" +
                $"FPS objetivo: {_targetFps}\n" +
                $"Datos PC (SAF): {(dataReady == 1 ? "Carpeta vinculada" : "Pendiente")}\n" +
                (string.IsNullOrEmpty(_safUri) ? "" : $"URI SAF: {_safUri}\n") +
                $"Escenas en APK: {SceneManager.sceneCountInBuildSettings} (solo Boot)\n" +
                $"Manifiesto: {manifestPath}";

            Debug.Log("[PaisCoronario] Boot ready.\n" + _statusLine);
        }

        private void Update()
        {
            if (Input.GetKeyDown(KeyCode.Escape))
            {
                Application.Quit();
            }
        }

        private void OnGUI()
        {
            if (SceneManager.sceneCountInBuildSettings > 1) return;

            if (_titleStyle == null)
            {
                _titleStyle = new GUIStyle(GUI.skin.label)
                {
                    alignment = TextAnchor.MiddleCenter,
                    fontStyle = FontStyle.Bold,
                    normal = { textColor = new Color(0.94f, 0.66f, 0.25f) }
                };
                _bodyStyle = new GUIStyle(GUI.skin.label)
                {
                    alignment = TextAnchor.UpperLeft,
                    wordWrap = true,
                    normal = { textColor = new Color(0.95f, 0.94f, 0.92f) }
                };
                _btnStyle = new GUIStyle(GUI.skin.button)
                {
                    fontStyle = FontStyle.Bold
                };
            }

            float w = Screen.width;
            float h = Screen.height;
            float minDim = Mathf.Min(w, h);
            _titleStyle.fontSize = Mathf.Max(18, Mathf.RoundToInt(minDim * 0.048f));
            _bodyStyle.fontSize = Mathf.Max(14, Mathf.RoundToInt(minDim * 0.028f));
            _btnStyle.fontSize = Mathf.Max(15, Mathf.RoundToInt(minDim * 0.032f));

            float boxW = Mathf.Min(w * 0.82f, 920f);
            float boxH = Mathf.Min(h * 0.70f, 520f);
            var box = new Rect((w - boxW) * 0.5f, (h - boxH) * 0.5f, boxW, boxH);

            GUI.color = new Color(0.06f, 0.07f, 0.11f, 0.92f);
            GUI.Box(box, GUIContent.none);
            GUI.color = Color.white;

            GUI.Label(new Rect(box.x + 20f, box.y + 18f, box.width - 40f, minDim * 0.09f), "PAÍS CORONARIO — BOOT", _titleStyle);
            GUI.Label(new Rect(box.x + 28f, box.y + minDim * 0.12f, box.width - 56f, box.height - minDim * 0.25f), _statusLine ?? "", _bodyStyle);

            float btnW = Mathf.Min(box.width * 0.55f, 340f);
            float btnH = Mathf.Max(44f, minDim * 0.09f);
            var btnRect = new Rect((w - btnW) * 0.5f, box.yMax - btnH - 22f, btnW, btnH);
            if (GUI.Button(btnRect, "Volver al Lanzador", _btnStyle))
            {
                Application.Quit();
            }
        }

        private static bool ReadLauncherBool(string key, bool fallback)
        {
#if UNITY_ANDROID && !UNITY_EDITOR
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

        private static string ReadLauncherString(string key, string fallback)
        {
#if UNITY_ANDROID && !UNITY_EDITOR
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
    }
}
