// Reconstructed 1:1 from Crow Country PC DXBC via HLSLcc (GLES3 compatible)
Shader "SFB/CC02RedDitherPoster"
{
    Properties
    {
        _MainTex ("Texture", 2D) = "white" {}
    }
    SubShader
    {
        Pass
        {
            ZTest Always
            ZWrite Off
            Cull Off

            CGPROGRAM
            #pragma vertex vert
            #pragma fragment frag
            #pragma target 3.5
            #include "UnityCG.cginc"

            sampler2D _MainTex;

            struct v2f
            {
                float4 pos : SV_POSITION;
                float2 uv : TEXCOORD0;
                float2 ditherPos : TEXCOORD1;
            };

            v2f vert(appdata_img v)
            {
                v2f o;
                o.pos = UnityObjectToClipPos(v.vertex);
                o.uv = v.texcoord;
                o.ditherPos = v.texcoord * float2(550.0, 400.0);
                return o;
            }

            fixed4 frag(v2f i) : SV_Target
            {
                static const float bayer[16] = {
                     0.00282353, -0.00658800,  0.00047060, -0.00894000,
                    -0.01129400, -0.00188000, -0.01364700, -0.00423500,
                    -0.00070588, -0.01011760,  0.00164706, -0.00776470,
                    -0.01482350, -0.00541176, -0.01247000, -0.00305880
                };

                int2 p = int2(i.ditherPos) & 3;
                float dither = bayer[p.x * 4 + p.y];

                float4 src = tex2D(_MainTex, i.uv);
                float3 col = lerp(src.rgb, float3(1.0, 1.0, 1.0), 0.075);
                col.r = lerp(col.r, 0.5, 0.03);
                col = floor((col + dither) * 16.0) * 0.0625;
                col = saturate(col);

                return float4(col, src.a);
            }
            ENDCG
        }
    }
}
