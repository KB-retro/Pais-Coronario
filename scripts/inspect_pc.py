#!/usr/bin/env python3
"""Inspect Unity PC *_Data directory (Playbook 01) using UnityPy."""
import os
import sys
import UnityPy


def main():
    if len(sys.argv) < 2:
        print(f"Usage: {sys.argv[0]} <path_to_Game_Data>")
        sys.exit(1)

    data_dir = sys.argv[1]
    env = UnityPy.load(os.path.join(data_dir, "globalgamemanagers"))
    for f in env.files.values():
        if hasattr(f, "unity_version"):
            print("unity_version:", f.unity_version)
            break

    for obj in env.objects:
        t = obj.type.name
        if t in ("PlayerSettings", "GraphicsSettings", "QualitySettings", "BuildSettings"):
            print(f"\n=== {t} ===")
            tree = obj.read_typetree()
            if t == "PlayerSettings":
                for k in ("companyName", "productName", "bundleVersion", "m_ActiveColorSpace", "defaultScreenWidth", "defaultScreenHeight"):
                    if k in tree:
                        print(f"  {k}: {tree[k]}")
            elif t == "GraphicsSettings":
                for k in ("m_CustomRenderPipeline", "m_TierSettings_Tier1", "m_TierSettings_Tier2", "m_TierSettings_Tier3", "m_ShaderDefinesPerShaderCompiler"):
                    if k in tree:
                        print(f"  {k}: {tree[k]}")
            elif t == "QualitySettings":
                print(f"  m_CurrentQuality: {tree.get('m_CurrentQuality')}")
                for idx, q in enumerate(tree.get("m_QualitySettings", [])):
                    print(f"  [{idx}] {q.get('name')}: pixelLightCount={q.get('pixelLightCount')}, shadows={q.get('shadows')}, shadowResolution={q.get('shadowResolution')}, softParticles={q.get('softParticles')}, antiAliasing={q.get('antiAliasing')}, vSyncCount={q.get('vSyncCount')}")
            elif t == "BuildSettings":
                scenes = tree.get("scenes", [])
                print(f"  scenes ({len(scenes)}): {scenes[:10]}...")


if __name__ == "__main__":
    main()
