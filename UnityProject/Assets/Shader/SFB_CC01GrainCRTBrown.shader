// Reconstructed 1:1 from Crow Country PC DXBC via HLSLcc (GLES3 compatible)
Shader "SFB/CC01GrainCRTBrown"
{
    Properties
    {
        _MainTex ("Render Input", 2D) = "white" {}
        _GrainTex ("Grain", 2D) = "white" {}
        _CRTTex ("CRT", 2D) = "white" {}
    }
    SubShader
    {
        Pass
        {
            ZTest Always
            ZWrite Off
            Cull Off

            CGPROGRAM
            #pragma vertex vert_img
            #pragma fragment frag
            #include "UnityCG.cginc"

            sampler2D _MainTex;
            sampler2D _GrainTex;
            sampler2D _CRTTex;

            fixed4 frag(v2f_img i) : SV_Target
            {
                float2 t = _Time.y * float2(10.0, 5.0);
                float2 ft = frac(abs(t)) * sign(t);
                float2 flip = step(0.5, ft);

                float2 gUvBase = i.uv * float2(0.6, 0.45) + float2(0.2, 0.3);
                float2 gUv = lerp(gUvBase, 1.0 - gUvBase, flip);
                float3 grain = tex2D(_GrainTex, gUv).rgb;
                grain.b = 0.0;

                float4 mainCol = tex2D(_MainTex, i.uv);
                float3 col = lerp(mainCol.rgb, grain, 0.114);

                float3 crt = tex2D(_CRTTex, i.uv * float2(56.476, 81.445)).rgb;
                col = lerp(col, col * crt, 0.039);
                col *= float3(0.900933, 0.893554, 0.878639);

                return float4(col, mainCol.a);
            }
            ENDCG
        }
    }
}
