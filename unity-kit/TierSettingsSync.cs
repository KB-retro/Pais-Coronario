using UnityEditor;
using UnityEditor.Rendering;
using UnityEngine.Rendering;

namespace UnityAndroidPortingKit
{
    /// <summary>
    /// Copies GraphicsTier settings (Tier1..Tier3) from Standalone (PC) to Android
    /// before BuildPipeline.BuildPlayer to avoid m_BuildTarget=13 YAML traps and
    /// VertexLit -> Forward regressions.
    /// </summary>
    public static class TierSettingsSync
    {
        public static void CopyStandaloneTiersToAndroid()
        {
            foreach (GraphicsTier tier in new[] { GraphicsTier.Tier1, GraphicsTier.Tier2, GraphicsTier.Tier3 })
            {
                TierSettings pcTs = EditorGraphicsSettings.GetTierSettings(BuildTargetGroup.Standalone, tier);
                EditorGraphicsSettings.SetTierSettings(BuildTargetGroup.Android, tier, pcTs);
            }
        }
    }
}
