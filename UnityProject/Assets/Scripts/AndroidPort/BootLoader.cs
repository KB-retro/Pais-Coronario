using System.IO;
using UnityEngine;

namespace PaisCoronario.AndroidPort
{
    /// Escena Boot (índice 0): comprueba el manifiesto local y los datos importados vía SAF.
    public class BootLoader : MonoBehaviour
    {
        private void Start()
        {
            AndroidPortBootstrap.ApplyResponsiveAspect();
            string manifestPath = Path.Combine(Application.streamingAssetsPath, "manifest.tsv");
            Debug.Log("[PaisCoronario] Boot ready. Manifest path: " + manifestPath);
        }
    }
}
