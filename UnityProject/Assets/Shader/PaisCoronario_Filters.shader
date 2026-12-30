// PaisCoronario - Multi-mode Image Filters (PSX Dither, CRT Trinitron, VHS 1990, Cine Survival, Noir, Night Vision, Vivid, Scanlines)
Shader "Hidden/PaisCoronario/Filters"
{
    Properties
    {
        _MainTex ("Source", 2D) = "white" {}
        _FilterMode ("Filter Mode", Int) = 0
        _DitherEnable ("PSX Dither", Float) = 0
        _CrtEnable ("CRT Enable", Float) = 0
    }

    SubShader
    {
        ZTest Always ZWrite Off Cull Off

        Pass
        {
            CGPROGRAM
            #pragma vertex vert_img
            #pragma fragment fragFilter
            #pragma target 3.0
            #include "UnityCG.cginc"

            sampler2D _MainTex;
            float4 _MainTex_TexelSize;
            int _FilterMode;
            float _DitherEnable;
            float _CrtEnable;

            float Hash12(float2 p)
            {
                float3 p3 = frac(float3(p.xyx) * 0.1031);
                p3 += dot(p3, p3.yzx + 33.33);
                return frac((p3.x + p3.y) * p3.z);
            }

            // 4x4 Bayer matrix threshold in [-0.5..0.5) without dynamic array indexing
            float Bayer4x4(float2 px)
            {
                float2 p = floor(px);
                float2 p2 = floor(p * 0.5);
                float2 a = fmod(p, 2.0);
                float2 b = fmod(p2, 2.0);
                float v2 = (a.x * 2.0 + a.y * 3.0) - 4.0 * a.x * a.y;
                float v4 = (b.x * 2.0 + b.y * 3.0) - 4.0 * b.x * b.y;
                return (v2 * 4.0 + v4) / 16.0 - 0.5;
            }

            float3 ApplyPsxDither(float3 col, float2 px)
            {
                float d = Bayer4x4(px) / 31.0;
                return floor(saturate(col + d) * 31.0 + 0.5) / 31.0;
            }

            float3 ApplyCRT(float3 col, float2 uv, float2 screenPx)
            {
                // Scanline modulation + subtle RGB aperture grille
                float scan = sin(uv.y * 702.0 * 3.14159265) * 0.5 + 0.5;
                float scanMask = lerp(0.76, 1.04, scan);
                float grille = lerp(0.92, 1.05, sin(screenPx.x * 3.14159265) * 0.5 + 0.5);

                // Subtle edge vignette
                float2 d = uv * 2.0 - 1.0;
                float vig = saturate(1.0 - dot(d, d) * 0.22);

                return col * scanMask * grille * vig;
            }

            fixed4 fragFilter(v2f_img i) : SV_Target
            {
                float2 uv = i.uv;
                float2 px = uv * _MainTex_TexelSize.zw;
                float3 col = tex2D(_MainTex, uv).rgb;

                // Dedicated visual preset modes
                if (_FilterMode == 1)
                {
                    // PSX Retro: 15-bit RGB555 Bayer Dither + slight warm contrast
                    col = ApplyPsxDither(col, px);
                }
                else if (_FilterMode == 2)
                {
                    // CRT Trinitron: Chromatic phosphor + scanlines + grille
                    float2 off = float2(_MainTex_TexelSize.x * 0.75, 0.0);
                    float r = tex2D(_MainTex, uv + off).r;
                    float b = tex2D(_MainTex, uv - off).b;
                    col = float3(r, col.g, b);
                    col = ApplyCRT(col, uv, px);
                }
                else if (_FilterMode == 3)
                {
                    // VHS Terror 1990: Tracking shimmer + chromatic bleed + analog grain
                    float t = _Time.y;
                    float jitter = (Hash12(float2(floor(uv.y * 180.0), floor(t * 24.0))) - 0.5) * 0.0025;
                    float2 vhsUv = float2(saturate(uv.x + jitter), uv.y);
                    float ca = 0.0028;
                    float r = tex2D(_MainTex, vhsUv + float2(ca, 0.0)).r;
                    float g = tex2D(_MainTex, vhsUv).g;
                    float b = tex2D(_MainTex, vhsUv - float2(ca, 0.0)).b;
                    col = float3(r, g, b);
                    float grain = (Hash12(px + t * 60.0) - 0.5) * 0.07;
                    col = saturate(col * 1.05 - 0.02 + grain);
                    float scan = sin(uv.y * 480.0 * 3.14159265) * 0.04;
                    col *= (1.0 - scan);
                }
                else if (_FilterMode == 4)
                {
                    // Cine Survival: Filmic S-curve + cool shadows / warm highlights + vignette
                    col = col * col * (3.0 - 2.0 * col);
                    float l = dot(col, float3(0.299, 0.587, 0.114));
                    col = lerp(col, col * float3(1.06, 1.01, 0.94), smoothstep(0.35, 0.85, l));
                    col = lerp(col, col * float3(0.92, 0.97, 1.08), 1.0 - smoothstep(0.0, 0.45, l));
                    float2 d = uv * 2.0 - 1.0;
                    col *= saturate(1.0 - dot(d, d) * 0.28);
                }
                else if (_FilterMode == 5)
                {
                    // Noir: High-contrast monochrome survival horror
                    float l = dot(col, float3(0.299, 0.587, 0.114));
                    l = saturate((l - 0.5) * 1.28 + 0.5);
                    float2 d = uv * 2.0 - 1.0;
                    l *= saturate(1.0 - dot(d, d) * 0.30);
                    col = float3(l, l * 0.98, l * 0.94);
                }
                else if (_FilterMode == 6)
                {
                    // Night Vision: Phosphor green + scanlines + grain
                    float l = dot(col, float3(0.299, 0.587, 0.114));
                    l = saturate(pow(l, 0.78) * 1.35);
                    float grain = (Hash12(px + _Time.y * 45.0) - 0.5) * 0.10;
                    float scan = lerp(0.84, 1.0, sin(uv.y * 520.0 * 3.14159265) * 0.5 + 0.5);
                    float2 d = uv * 2.0 - 1.0;
                    float vig = saturate(1.0 - dot(d, d) * 0.38);
                    col = float3(0.14, 1.0, 0.28) * (l + grain) * scan * vig;
                }
                else if (_FilterMode == 7)
                {
                    // Colores Vivos: Vibrance + crisp contrast
                    float l = dot(col, float3(0.299, 0.587, 0.114));
                    float maxC = max(col.r, max(col.g, col.b));
                    float minC = min(col.r, min(col.g, col.b));
                    float sat = maxC - minC;
                    float boost = 1.0 + (1.0 - sat) * 0.42;
                    col = lerp(float3(l, l, l), col, boost);
                    col = saturate((col - 0.5) * 1.08 + 0.5);
                }
                else if (_FilterMode == 8)
                {
                    // Líneas de escaneo: scanlines limpias alineadas a píxeles (sin moiré ni aberración CRT)
                    float pitch = max(2.0, round(_MainTex_TexelSize.w / 270.0));
                    float phase = frac(px.y / pitch);
                    float wave = 0.5 - 0.5 * cos(phase * 6.2831853);
                    float scanMask = lerp(0.70, 1.08, wave);
                    col *= scanMask;
                }

                // Legacy/Independent toggles from Opciones -> Imagen when FilterMode == 0
                if (_FilterMode == 0)
                {
                    if (_DitherEnable > 0.5)
                    {
                        col = ApplyPsxDither(col, px);
                    }
                    if (_CrtEnable > 0.5)
                    {
                        col = ApplyCRT(col, uv, px);
                    }
                }

                return fixed4(saturate(col), 1.0);
            }
            ENDCG
        }
    }
    Fallback Off
}
