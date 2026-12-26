using System.Collections.Generic;
using UnityEditor.Build;
using UnityEditor.Rendering;
using UnityEngine;
using UnityEngine.Rendering;

public class ShaderStripper : IPreprocessShaders
{
    public int callbackOrder => 0;

    private static readonly HashSet<string> BlockedNames = new HashSet<string>
    {
        "LIGHTMAP_ON",
        "DIRLIGHTMAP_COMBINED",
        "DYNAMICLIGHTMAP_ON",
        "LIGHTMAP_SHADOW_MIXING",
        "SHADOWS_SHADOWMASK",
        "FOG_EXP",
        "FOG_EXP2",
        "STEREO_INSTANCING_ON",
        "STEREO_MULTIVIEW_ON",
        "UNITY_SINGLE_PASS_STEREO",
        "LOD_FADE_CROSSFADE",
        "EDITOR_VISUALIZATION",
        "_NORMALMAP",
        "_PARALLAXMAP",
        "_SMOOTHNESS_TEXTURE_ALBEDO_CHANNEL_A",
        "_SPECGLOSSMAP",
        "_REQUIRE_UV2",
        "POINT_COOKIE",
        "DIRECTIONAL_COOKIE"
    };

    public void OnProcessShader(Shader shader, ShaderSnippetData snippet, IList<ShaderCompilerData> data)
    {
        int before = data.Count;
        if (snippet.passName == "DEFERRED" || snippet.passName == "META")
        {
            data.Clear();
            if (before >= 100)
            {
                Debug.Log($"[ShaderStripper] {shader.name} pass {snippet.passName}: {before} -> 0");
            }
            return;
        }

        for (int i = data.Count - 1; i >= 0; --i)
        {
            ShaderKeyword[] kws = data[i].shaderKeywordSet.GetShaderKeywords();
            for (int k = 0; k < kws.Length; k++)
            {
                string globalName = ShaderKeyword.GetGlobalKeywordName(kws[k]);
                string localName = ShaderKeyword.GetKeywordName(shader, kws[k]);
                if ((!string.IsNullOrEmpty(globalName) && BlockedNames.Contains(globalName))
                    || (!string.IsNullOrEmpty(localName) && BlockedNames.Contains(localName)))
                {
                    data.RemoveAt(i);
                    break;
                }
            }
        }
        if (before >= 100)
        {
            Debug.Log($"[ShaderStripper] {shader.name} pass {snippet.passName}: {before} -> {data.Count}");
        }
    }
}
