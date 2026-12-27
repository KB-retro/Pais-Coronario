using UnityEngine;

namespace PaisCoronario.AndroidPort
{
    /// <summary>
    /// Post-procesado GLES3 en tiempo real:
    /// - Escala de resolución (0.5x .. 1.5x)
    /// - FXAA 3.11-style
    /// - AMD CAS / AMD FSR 1.0 (EASU + RCAS)
    /// - Filtros visuales (PSX Dither, CRT Trinitron, VHS 1990, Cine Survival, Noir, Visión Nocturna, Colores Vivos)
    /// </summary>
    public class PaisCoronarioPostFX : MonoBehaviour
    {
        private static readonly float[] ScaleValues = { 0.5f, 0.75f, 1.0f, 1.25f, 1.5f };
        private static readonly float[] SharpValues = { 0.2f, 0.5f, 0.8f, 1.0f };

        private int _upscaler;      // 0=Off, 1=FXAA, 2=CAS, 3=FSR1, 4=FXAA+FSR1
        private int _resScaleIdx;   // 0=0.5x, 1=0.75x, 2=1.0x, 3=1.25x, 4=1.5x
        private int _sharpIdx;      // 0=0.2, 1=0.5, 2=0.8, 3=1.0
        private int _filterMode;    // 0..7
        private bool _crtFilter;
        private bool _psxDither;

        private Material _fsrMat;
        private Material _fxaaMat;
        private Material _filterMat;
        private bool _shadersInit;

        private void Awake()
        {
            RefreshPrefs();
            EnsureMaterials();
        }

        public void RefreshPrefs()
        {
            _upscaler = Mathf.Clamp(AndroidPortBootstrap.ReadLauncherInt("PC_Upscaler", 0), 0, 4);
            _resScaleIdx = Mathf.Clamp(AndroidPortBootstrap.ReadLauncherInt("PC_ResScale", 2), 0, 4);
            _sharpIdx = Mathf.Clamp(AndroidPortBootstrap.ReadLauncherInt("PC_Sharpness", 1), 0, 3);
            _filterMode = Mathf.Clamp(AndroidPortBootstrap.ReadLauncherInt("PC_VisualFilter", 0), 0, 7);
            _crtFilter = AndroidPortBootstrap.ReadLauncherBool("PC_CrtFilter", true);
            _psxDither = AndroidPortBootstrap.ReadLauncherBool("PC_PsxDither", true);
        }

        private void EnsureMaterials()
        {
            if (_shadersInit) return;
            _shadersInit = true;
            _fsrMat = CreateMat("Hidden/PaisCoronario/FSR1");
            _fxaaMat = CreateMat("Hidden/PaisCoronario/FXAA");
            _filterMat = CreateMat("Hidden/PaisCoronario/Filters");
        }

        private static Material CreateMat(string shaderName)
        {
            Shader s = Shader.Find(shaderName);
            if (s == null || !s.isSupported) return null;
            return new Material(s) { hideFlags = HideFlags.HideAndDontSave };
        }

        private void OnDestroy()
        {
            if (_fsrMat != null) Destroy(_fsrMat);
            if (_fxaaMat != null) Destroy(_fxaaMat);
            if (_filterMat != null) Destroy(_filterMat);
        }

        private void OnRenderImage(RenderTexture src, RenderTexture dest)
        {
            if (src == null)
            {
                Graphics.Blit(src, dest);
                return;
            }

            EnsureMaterials();

            bool needFilter = _filterMode > 0 || (_filterMode == 0 && (_crtFilter || _psxDither));
            bool needFxaa = (_upscaler == 1 || _upscaler == 4) && _fxaaMat != null;
            bool needEasu = (_upscaler == 3 || _upscaler == 4) && _fsrMat != null;
            bool needRcas = (_upscaler == 2 || _upscaler == 3 || _upscaler == 4) && _fsrMat != null;
            float scale = ScaleValues[_resScaleIdx];
            bool needScale = Mathf.Abs(scale - 1.0f) > 0.01f;

            if (!needFilter && !needFxaa && !needEasu && !needRcas && !needScale)
            {
                BlitToDestination(src, dest);
                return;
            }

            RenderTexture current = src;
            RenderTexture rtScaled = null;
            RenderTexture rtFxaa = null;
            RenderTexture rtEasu = null;
            RenderTexture rtRcas = null;

            try
            {
                // 1. Optional resolution scaling
                if (needScale)
                {
                    int sw = Mathf.Max(64, Mathf.RoundToInt(src.width * scale));
                    int sh = Mathf.Max(64, Mathf.RoundToInt(src.height * scale));
                    rtScaled = RenderTexture.GetTemporary(sw, sh, 0, src.format);
                    rtScaled.filterMode = FilterMode.Bilinear;
                    Graphics.Blit(current, rtScaled);
                    current = rtScaled;
                }

                // 2. FXAA pass
                if (needFxaa)
                {
                    rtFxaa = RenderTexture.GetTemporary(current.width, current.height, 0, src.format);
                    rtFxaa.filterMode = FilterMode.Bilinear;
                    Graphics.Blit(current, rtFxaa, _fxaaMat);
                    current = rtFxaa;
                }

                // 3. AMD FSR 1.0 EASU (upscale to target viewport size)
                if (needEasu)
                {
                    int outW = dest != null ? dest.width : src.width;
                    int outH = dest != null ? dest.height : src.height;
                    rtEasu = RenderTexture.GetTemporary(outW, outH, 0, src.format);
                    rtEasu.filterMode = FilterMode.Bilinear;
                    Graphics.Blit(current, rtEasu, _fsrMat, 0);
                    current = rtEasu;
                }

                // 4. AMD RCAS / CAS sharpening
                if (needRcas)
                {
                    _fsrMat.SetFloat("_Sharpness", SharpValues[_sharpIdx]);
                    if (needFilter && _filterMat != null)
                    {
                        rtRcas = RenderTexture.GetTemporary(current.width, current.height, 0, src.format);
                        rtRcas.filterMode = FilterMode.Bilinear;
                        Graphics.Blit(current, rtRcas, _fsrMat, 1);
                        current = rtRcas;
                    }
                    else
                    {
                        BlitToDestination(current, dest, _fsrMat, 1);
                        return;
                    }
                }

                // 5. Visual filter / CRT / PSX Dither
                if (needFilter && _filterMat != null)
                {
                    _filterMat.SetInt("_FilterMode", _filterMode);
                    _filterMat.SetFloat("_CrtEnable", _crtFilter ? 1f : 0f);
                    _filterMat.SetFloat("_DitherEnable", _psxDither ? 1f : 0f);
                    BlitToDestination(current, dest, _filterMat);
                    return;
                }

                BlitToDestination(current, dest);
            }
            finally
            {
                if (rtScaled != null) RenderTexture.ReleaseTemporary(rtScaled);
                if (rtFxaa != null) RenderTexture.ReleaseTemporary(rtFxaa);
                if (rtEasu != null) RenderTexture.ReleaseTemporary(rtEasu);
                if (rtRcas != null) RenderTexture.ReleaseTemporary(rtRcas);
            }
        }

        private static void BlitToDestination(RenderTexture source, RenderTexture dest, Material mat = null, int pass = -1)
        {
            Rect vp = AndroidPortBootstrap.CurrentViewport;
            if (dest != null || (vp.width >= 0.999f && vp.height >= 0.999f))
            {
                if (mat != null)
                {
                    if (pass >= 0) Graphics.Blit(source, dest, mat, pass);
                    else Graphics.Blit(source, dest, mat);
                }
                else
                {
                    Graphics.Blit(source, dest);
                }
                return;
            }

            RenderTexture temp = null;
            try
            {
                RenderTexture finalTex = source;
                if (mat != null)
                {
                    temp = RenderTexture.GetTemporary(source.width, source.height, 0, source.format);
                    temp.filterMode = FilterMode.Bilinear;
                    if (pass >= 0) Graphics.Blit(source, temp, mat, pass);
                    else Graphics.Blit(source, temp, mat);
                    finalTex = temp;
                }

                RenderTexture.active = null;
                GL.PushMatrix();
                GL.LoadPixelMatrix(0, Screen.width, Screen.height, 0);
                GL.Clear(false, true, Color.black);
                Rect pxRect = new Rect(
                    Mathf.Round(vp.x * Screen.width),
                    Mathf.Round((1f - vp.y - vp.height) * Screen.height),
                    Mathf.Round(vp.width * Screen.width),
                    Mathf.Round(vp.height * Screen.height));
                Graphics.DrawTexture(pxRect, finalTex);
                GL.PopMatrix();
            }
            finally
            {
                if (temp != null) RenderTexture.ReleaseTemporary(temp);
            }
        }
    }
}
