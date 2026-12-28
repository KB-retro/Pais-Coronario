// Reconstructed 1:1 from Crow Country PC DXBC via HLSLcc (GLES3 compatible)
Shader "SFB/CC04NoiseColourVignette"
{
    Properties
    {
        _MainTex ("Texture", 2D) = "white" {}
        _BlurTex ("Texture", 2D) = "white" {}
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
            sampler2D _BlurTex;
            float4x4 colorMat;
            float _newSwitch;

            fixed4 frag(v2f_img i) : SV_Target
            {
                float4 col = tex2D(_MainTex, i.uv);

                if (_newSwitch < 0.5)
                {
                    float dx1 = 0.000400641031;
                    float dx2 = 0.000801282062;
                    float dy  = 0.000712250709;

                    float3 bC  = tex2D(_BlurTex, i.uv).rgb;
                    float3 bR1 = tex2D(_BlurTex, i.uv + float2( dx1, 0)).rgb;
                    float3 bL1 = tex2D(_BlurTex, i.uv + float2(-dx1, 0)).rgb;
                    float3 bR2 = tex2D(_BlurTex, i.uv + float2( dx2, 0)).rgb;
                    float3 bL2 = tex2D(_BlurTex, i.uv + float2(-dx2, 0)).rgb;

                    float3 bU  = tex2D(_BlurTex, i.uv + float2(0,  dy)).rgb;
                    float3 bUR = tex2D(_BlurTex, i.uv + float2( dx1,  dy)).rgb;
                    float3 bUL = tex2D(_BlurTex, i.uv + float2(-dx1,  dy)).rgb;
                    float3 bD  = tex2D(_BlurTex, i.uv + float2(0, -dy)).rgb;
                    float3 bDR = tex2D(_BlurTex, i.uv + float2( dx1, -dy)).rgb;
                    float3 bDL = tex2D(_BlurTex, i.uv + float2(-dx1, -dy)).rgb;

                    float3 s0 = float3(bR1.r, bC.g, bL1.b);
                    float3 m0 = max(col.rgb, s0);
                    float3 baseAvg = 0.5 * m0 + 0.5 * s0;

                    float3 s1 = float3(bUR.r, bU.g, bUL.b);
                    float3 s2 = float3(bDR.r, bD.g, bDL.b);
                    float3 s3 = float3(bR2.r, bR1.g, bC.b);
                    float3 s4 = float3(bC.r,  bL1.g, bL2.b);
                    float3 maxHalo = max(max(baseAvg, max(s1, s2)), max(s3, s4));

                    col.rgb = 0.5 * maxHalo + 0.5 * baseAvg;
                }

                float t = _Time.y * (1.0 / 60.0);
                t = (frac(abs(t)) * sign(t)) * 60.0;
                float2 px = i.uv * float2(1248.0, 702.0);
                float2 sp = sin(fmod(px, 6.2831853));
                float2 n2 = frac(cos(fmod((sp * px + t) * 89.42, 6.2831853)) * 343.42);
                float n3 = frac(cos(fmod((sp.x * sp.y + t) * 89.42, 6.2831853)) * 343.42);
                float3 noise = float3(n2.x, n2.y, n3);

                col.rgb = lerp(col.rgb, saturate(col.rgb * noise), 0.04);
                col.rgb = lerp(col.rgb, saturate(col.rgb * noise.x), 0.04);

                float4 c = mul(colorMat, float4(col.rgb, 1.0));
                float dist = length(float2(0.5, 0.5) - i.uv);
                float vig = saturate((1.0 - dist * 1.41421294) * 4.0);
                c.rgb = c.rgb * (0.75 + 0.25 * vig);

                return float4(c.rgb, col.a);
            }
            ENDCG
        }
    }
}
