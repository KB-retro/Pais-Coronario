// Reconstructed 1:1 from Crow Country PC DXBC via HLSLcc (GLES3 compatible)
Shader "SFB/CC03BlurChromatic"
{
    Properties
    {
        _MainTex ("Texture Image", 2D) = "white" {}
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
            float _switch;

            fixed4 frag(v2f_img i) : SV_Target
            {
                float3 up    = tex2D(_MainTex, i.uv + float2(0.0,  0.00142450142)).rgb;
                float3 down  = tex2D(_MainTex, i.uv + float2(0.0, -0.00142450142)).rgb;
                float3 left  = tex2D(_MainTex, i.uv + float2(-0.000801282062, 0.0)).rgb;
                float3 right = tex2D(_MainTex, i.uv + float2( 0.000801282062, 0.0)).rgb;
                float3 center = tex2D(_MainTex, i.uv).rgb;

                bool isSwitch = _switch > 0.5;
                float wSide = isSwitch ? 0.113 : 0.0965311155;
                float wCenter = isSwitch ? 0.09 : 0.159153119;

                float3 sum = left * wSide + down * wSide + up * wSide;
                if (isSwitch)
                {
                    float3 c1 = float3(center.r, left.g, left.b);
                    float3 c2 = float3(right.r, center.g, left.b);
                    float3 c3 = float3(right.r, right.g, center.b);
                    sum += c1 * wSide + c2 * wCenter + c3 * wSide;
                }
                else
                {
                    sum += left * wSide + center * wCenter + right * wSide;
                }

                return float4(sum * 1.83486, 1.0);
            }
            ENDCG
        }
    }
}
