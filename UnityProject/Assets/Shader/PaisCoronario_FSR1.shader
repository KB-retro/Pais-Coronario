// PaisCoronario - AMD FidelityFX Super Resolution 1.0 (EASU + RCAS) & CAS for GLES3
Shader "Hidden/PaisCoronario/FSR1"
{
    Properties
    {
        _MainTex ("Source", 2D) = "white" {}
        _Sharpness ("Sharpness", Range(0.0, 1.0)) = 0.65
    }

    CGINCLUDE
    #include "UnityCG.cginc"

    sampler2D _MainTex;
    float4 _MainTex_TexelSize;
    float _Sharpness;

    float Luma(float3 c)
    {
        return dot(c, float3(0.299, 0.587, 0.114));
    }

    // Pass 0: EASU (Edge-Adaptive Spatial Upsampling)
    fixed4 fragEASU(v2f_img i) : SV_Target
    {
        float2 texSize = _MainTex_TexelSize.zw;
        float2 invSize = _MainTex_TexelSize.xy;

        float2 pp = i.uv * texSize - 0.5;
        float2 fp = floor(pp);
        float2 f = pp - fp;
        float2 baseUV = (fp + 0.5) * invSize;

        // 3x3 + cross neighborhood for directional edge estimation
        float3 cTL = tex2D(_MainTex, baseUV + float2(-1.0, -1.0) * invSize).rgb;
        float3 cT  = tex2D(_MainTex, baseUV + float2( 0.0, -1.0) * invSize).rgb;
        float3 cTR = tex2D(_MainTex, baseUV + float2( 1.0, -1.0) * invSize).rgb;
        float3 cL  = tex2D(_MainTex, baseUV + float2(-1.0,  0.0) * invSize).rgb;
        float3 cC  = tex2D(_MainTex, baseUV).rgb;
        float3 cR  = tex2D(_MainTex, baseUV + float2( 1.0,  0.0) * invSize).rgb;
        float3 cBL = tex2D(_MainTex, baseUV + float2(-1.0,  1.0) * invSize).rgb;
        float3 cB  = tex2D(_MainTex, baseUV + float2( 0.0,  1.0) * invSize).rgb;
        float3 cBR = tex2D(_MainTex, baseUV + float2( 1.0,  1.0) * invSize).rgb;

        float lT = Luma(cT);
        float lL = Luma(cL);
        float lC = Luma(cC);
        float lR = Luma(cR);
        float lB = Luma(cB);

        // Sobel-like gradient for edge direction and anisotropy
        float gx = (lR - lL);
        float gy = (lB - lT);
        float gLen = sqrt(gx * gx + gy * gy) + 1e-5;
        float2 dir = float2(gx, gy) / gLen;

        // Edge strength (0..1)
        float edge = saturate(gLen * 4.0);

        // Directional Lanczos-like 4-tap filter along/across edge
        float2 texelA = baseUV + float2(f.x, 0.0) * invSize;
        float2 texelB = baseUV + float2(0.0, f.y) * invSize;

        // Standard bilinear in neighborhood
        float3 bi = lerp(lerp(cC, cR, f.x), lerp(cB, cBR, f.x), f.y);

        // Edge-aligned sharper reconstruction
        float3 minN = min(min(min(cT, cB), min(cL, cR)), cC);
        float3 maxN = max(max(max(cT, cB), max(cL, cR)), cC);

        // Negative lobe sharpening along the edge normal
        float2 p1 = i.uv - dir * invSize * 0.5;
        float2 p2 = i.uv + dir * invSize * 0.5;
        float3 s1 = tex2D(_MainTex, p1).rgb;
        float3 s2 = tex2D(_MainTex, p2).rgb;
        float3 edgeSharp = bi * 1.35 - (s1 + s2) * 0.175;

        // Clamp to local neighborhood to eliminate ringing
        edgeSharp = clamp(edgeSharp, minN, maxN);
        float3 outCol = lerp(bi, edgeSharp, edge * 0.85);

        return fixed4(saturate(outCol), 1.0);
    }

    // Pass 1: RCAS (Robust Contrast Adaptive Sharpening)
    fixed4 fragRCAS(v2f_img i) : SV_Target
    {
        float2 inv = _MainTex_TexelSize.xy;

        float3 n = tex2D(_MainTex, i.uv + float2( 0.0, -1.0) * inv).rgb;
        float3 w = tex2D(_MainTex, i.uv + float2(-1.0,  0.0) * inv).rgb;
        float3 c = tex2D(_MainTex, i.uv).rgb;
        float3 e = tex2D(_MainTex, i.uv + float2( 1.0,  0.0) * inv).rgb;
        float3 s = tex2D(_MainTex, i.uv + float2( 0.0,  1.0) * inv).rgb;

        float lN = Luma(n);
        float lW = Luma(w);
        float lC = Luma(c);
        float lE = Luma(e);
        float lS = Luma(s);

        float minL = min(lC, min(min(lN, lS), min(lW, lE)));
        float maxL = max(lC, max(max(lN, lS), max(lW, lE)));

        // Avoid division by zero and noise amplification on flat/dark areas
        float amp = saturate(min(minL, 1.0 - maxL) / max(maxL, 1e-4));
        amp = sqrt(amp);

        float peak = lerp(-0.08, -0.22, saturate(_Sharpness));
        float weight = amp * peak;

        // Normalize sharpening kernel
        float3 outCol = (c + (n + w + e + s) * weight) / (1.0 + 4.0 * weight);

        // Local neighborhood clamp
        float3 minRGB = min(c, min(min(n, s), min(w, e)));
        float3 maxRGB = max(c, max(max(n, s), max(w, e)));
        outCol = clamp(outCol, minRGB * 0.96, maxRGB * 1.04);

        return fixed4(saturate(outCol), 1.0);
    }
    ENDCG

    SubShader
    {
        ZTest Always ZWrite Off Cull Off

        Pass
        {
            Name "EASU"
            CGPROGRAM
            #pragma vertex vert_img
            #pragma fragment fragEASU
            #pragma target 3.0
            ENDCG
        }

        Pass
        {
            Name "RCAS"
            CGPROGRAM
            #pragma vertex vert_img
            #pragma fragment fragRCAS
            #pragma target 3.0
            ENDCG
        }
    }
    Fallback Off
}
