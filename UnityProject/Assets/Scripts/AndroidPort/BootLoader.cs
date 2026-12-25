using System.IO;
using UnityEngine;
using UnityEngine.SceneManagement;

namespace PaisCoronario.AndroidPort
{
    /// <summary>
    /// Escena Boot (índice 0): comprueba el estado de los datos importados
    /// y carga la primera escena del juego si está incluida en el build.
    /// </summary>
    public class BootLoader : MonoBehaviour
    {
        private string _statusLine;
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

            int targetFps = AndroidPortBootstrap.ReadLauncherInt("PC_TargetFps", 60);
            int aspectMode = AndroidPortBootstrap.ReadLauncherInt("PC_AspectMode", 0);
            bool dataReady = AndroidPortBootstrap.ReadLauncherBool("PC_DataReady", false);
            string source = AndroidPortBootstrap.ReadLauncherString("PC_DataSource", "");
            string srcLabel = source == "zip" ? "Archivo ZIP" : (source == "dir" ? "Carpeta PC" : "Pendiente");
            string aspectDesc = aspectMode == 1 ? "Forzado 16:9" : (aspectMode == 2 ? "Forzado 4:3" : "Auto 16:9 / 4:3");

            string manifestPath = Path.Combine(Application.streamingAssetsPath, "manifest.tsv");
            _statusLine =
                $"Versión: {Application.version}\n" +
                $"Resolución: {Screen.width}x{Screen.height} ({aspectDesc})\n" +
                $"FPS objetivo: {targetFps}\n" +
                $"Datos PC: {(dataReady ? "Importados (" + srcLabel + ")" : "Pendiente")}\n" +
                $"Escenas en APK: {SceneManager.sceneCountInBuildSettings} (solo Boot)\n" +
                $"Manifiesto: {manifestPath}\n\n" +
                "Este APK todavía solo contiene el lanzador y la escena Boot (sin las 63 escenas del juego).";

            Debug.Log("[CrowCountry] Boot ready.\n" + _statusLine);
        }

        private void Update()
        {
            if (Input.GetKeyDown(KeyCode.Escape) || Input.GetKeyDown(KeyCode.JoystickButton1))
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

            float boxW = Mathf.Min(w * 0.84f, 940f);
            float boxH = Mathf.Min(h * 0.72f, 540f);
            var box = new Rect((w - boxW) * 0.5f, (h - boxH) * 0.5f, boxW, boxH);

            GUI.color = new Color(0.06f, 0.07f, 0.11f, 0.94f);
            GUI.Box(box, GUIContent.none);
            GUI.color = Color.white;

            GUI.Label(new Rect(box.x + 20f, box.y + 18f, box.width - 40f, minDim * 0.09f), "CROW COUNTRY — BOOT", _titleStyle);
            GUI.Label(new Rect(box.x + 28f, box.y + minDim * 0.12f, box.width - 56f, box.height - minDim * 0.26f), _statusLine ?? "", _bodyStyle);

            float btnW = Mathf.Min(box.width * 0.55f, 340f);
            float btnH = Mathf.Max(46f, minDim * 0.095f);
            var btnRect = new Rect((w - btnW) * 0.5f, box.yMax - btnH - 22f, btnW, btnH);
            if (GUI.Button(btnRect, "Volver al Lanzador", _btnStyle))
            {
                Application.Quit();
            }
        }
    }
}
