// PaisCoronario - FXAA 3.11-style Edge-Aware Anti-Aliasing for GLES3
Shader "Hidden/PaisCoronario/FXAA"
{
    Properties
    {
        _MainTex ("Source", 2D) = "white" {}
    }

    SubShader
    {
        ZTest Always ZWrite Off Cull Off

        Pass
        {
            CGPROGRAM
            #pragma vertex vert_img
            #pragma fragment fragFXAA
            #pragma target 3.0
            #include "UnityCG.cginc"

            sampler2D _MainTex;
            float4 _MainTex_TexelSize;

            float FxaaLuma(float3 rgb)
            {
                return dot(rgb, float3(0.299, 0.587, 0.114));
            }

            fixed4 fragFXAA(v2f_img i) : SV_Target
            {
                float2 rcpFrame = _MainTex_TexelSize.xy;
                float2 uv = i.uv;

                float3 rgbNW = tex2D(_MainTex, uv + float2(-1.0, -1.0) * rcpFrame).rgb;
                float3 rgbNE = tex2D(_MainTex, uv + float2( 1.0, -1.0) * rcpFrame).rgb;
                float3 rgbSW = tex2D(_MainTex, uv + float2(-1.0,  1.0) * rcpFrame).rgb;
                float3 rgbSE = tex2D(_MainTex, uv + float2( 1.0,  1.0) * rcpFrame).rgb;
                float3 rgbM  = tex2D(_MainTex, uv).rgb;

                float lumaNW = FxaaLuma(rgbNW);
                float lumaNE = FxaaLuma(rgbNE);
                float lumaSW = FxaaLuma(rgbSW);
                float lumaSE = FxaaLuma(rgbSE);
                float lumaM  = FxaaLuma(rgbM);

                float lumaMin = min(lumaM, min(min(lumaNW, lumaNE), min(lumaSW, lumaSE)));
                float lumaMax = max(lumaM, max(max(lumaNW, lumaNE), max(lumaSW, lumaSE)));

                float range = lumaMax - lumaMin;
                if (range < max(0.0312, lumaMax * 0.125))
                {
                    return fixed4(rgbM, 1.0);
                }

                float2 dir;
                dir.x = -((lumaNW + lumaNE) - (lumaSW + lumaSE));
                dir.y =  ((lumaNW + lumaSW) - (lumaNE + lumaSE));

                float dirReduce = max((lumaNW + lumaNE + lumaSW + lumaSE) * (0.25 * 0.125), 1.0 / 128.0);
                float rcpDirMin = 1.0 / (min(abs(dir.x), abs(dir.y)) + dirReduce);

                dir = clamp(dir * rcpDirMin, float2(-8.0, -8.0), float2(8.0, 8.0)) * rcpFrame;

                float3 rgbA = 0.5 * (
                    tex2D(_MainTex, uv + dir * (1.0 / 3.0 - 0.5)).rgb +
                    tex2D(_MainTex, uv + dir * (2.0 / 3.0 - 0.5)).rgb);

                float3 rgbB = rgbA * 0.5 + 0.25 * (
                    tex2D(_MainTex, uv + dir * -0.5).rgb +
                    tex2D(_MainTex, uv + dir *  0.5).rgb);

                float lumaB = FxaaLuma(rgbB);
                if (lumaB < lumaMin || lumaB > lumaMax)
                {
                    return fixed4(rgbA, 1.0);
                }
                return fixed4(rgbB, 1.0);
            }
            ENDCG
        }
    }
    Fallback Off
}
