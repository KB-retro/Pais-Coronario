// Reconstructed 1:1 from Crow Country PC DXBC via HLSLcc (GLES3 compatible)
Shader "Unlit/UIPixelate"
{
    Properties
    {
        [PerRendererData] _MainTex ("Texture", 2D) = "white" {}
        _BlendMode ("Blend Mode", Float) = 0
        _BlendSrc ("Blend mode Source Colour", Float) = 1
        _BlendDst ("Blend mode Destination Colour", Float) = 10
        _IsPreMul ("Is shader pre-multiplied alpha", Float) = 1
    }
    SubShader
    {
        Tags { "Queue"="Transparent" "IgnoreProjector"="True" "RenderType"="Transparent" "PreviewType"="Plane" "CanUseSpriteAtlas"="True" }
        LOD 100
        Cull Off
        Lighting Off
        ZWrite Off
        Blend [_BlendSrc] [_BlendDst]

        Pass
        {
            CGPROGRAM
            #pragma vertex vert
            #pragma fragment frag
            #include "UnityCG.cginc"

            sampler2D _MainTex;
            float4 _MainTex_ST;

            struct appdata
            {
                float4 vertex : POSITION;
                fixed4 color : COLOR;
                float2 uv : TEXCOORD0;
                float4 uv1 : TEXCOORD1;
            };

            struct v2f
            {
                float4 pos : SV_POSITION;
                fixed4 color : COLOR;
                float2 uv : TEXCOORD0;
                float4 uv1 : TEXCOORD1;
            };

            v2f vert(appdata v)
            {
                v2f o;
                o.pos = UnityObjectToClipPos(v.vertex);
                o.uv = TRANSFORM_TEX(v.uv, _MainTex);
                o.uv1 = v.uv1;
                o.color = v.color;
                return o;
            }

            fixed4 frag(v2f i) : SV_Target
            {
                float2 uv = i.uv;
                if (i.uv1.z > 0.0 && i.uv1.w > 0.0)
                {
                    uv = (floor(i.uv * i.uv1.zw + i.uv1.xy) + 0.5 - i.uv1.xy) / i.uv1.zw;
                }
                fixed4 col = tex2D(_MainTex, uv) * i.color;
                col.rgb *= col.a;
                return col;
            }
            ENDCG
        }
    }
}
