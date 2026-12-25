Shader "TextMeshPro/Distance Field" {
	Properties {
		_FaceColor ("Face Color", Color) = (1,1,1,1)
		_FaceDilate ("Face Dilate", Range(-1,1)) = 0
		_OutlineColor ("Outline Color", Color) = (0,0,0,1)
		_OutlineWidth ("Outline Thickness", Range(0,1)) = 0
		_OutlineSoftness ("Outline Softness", Range(0,1)) = 0
		_MainTex ("Font Atlas", 2D) = "white" {}
		_WeightNormal ("Weight Normal", Float) = 0
		_WeightBold ("Weight Bold", Float) = 0.5
		_ScaleRatioA ("Scale Ratio A", Float) = 1
		_ScaleRatioB ("Scale Ratio B", Float) = 1
		_ScaleRatioC ("Scale Ratio C", Float) = 1
		_ScaleX ("Scale X", Float) = 1
		_ScaleY ("Scale Y", Float) = 1
		_GradientScale ("Gradient Scale", Float) = 5
		_TextureWidth ("Texture Width", Float) = 512
		_TextureHeight ("Texture Height", Float) = 512
		_ClipRect ("Clip Rect", Vector) = (-32767,-32767,32767,32767)
		_StencilComp ("Stencil Comparison", Float) = 8
		_Stencil ("Stencil ID", Float) = 0
		_StencilOp ("Stencil Operation", Float) = 0
		_StencilWriteMask ("Stencil Write Mask", Float) = 255
		_StencilReadMask ("Stencil Read Mask", Float) = 255
		_ColorMask ("Color Mask", Float) = 15
	}
	SubShader {
		Tags { "Queue"="Transparent" "IgnoreProjector"="True" "RenderType"="Transparent" }
		Stencil {
			Ref [_Stencil]
			Comp [_StencilComp]
			Pass [_StencilOp]
			ReadMask [_StencilReadMask]
			WriteMask [_StencilWriteMask]
		}
		Cull Off
		ZWrite Off
		ZTest [unity_GUIZTestMode]
		Blend One OneMinusSrcAlpha
		ColorMask [_ColorMask]

		Pass {
			CGPROGRAM
			#pragma target 3.0
			#pragma vertex vert
			#pragma fragment frag
			#include "UnityCG.cginc"
			#include "UnityUI.cginc"

			sampler2D _MainTex;
			fixed4 _FaceColor;
			fixed4 _OutlineColor;
			float _FaceDilate;
			float _OutlineWidth;
			float _OutlineSoftness;
			float _ScaleRatioA;
			float _GradientScale;
			float4 _ClipRect;

			struct appdata {
				float4 vertex : POSITION;
				fixed4 color : COLOR;
				float2 uv : TEXCOORD0;
			};

			struct v2f {
				float4 pos : SV_POSITION;
				fixed4 color : COLOR;
				float2 uv : TEXCOORD0;
				float4 worldPos : TEXCOORD1;
			};

			v2f vert(appdata v) {
				v2f o;
				o.worldPos = v.vertex;
				o.pos = UnityObjectToClipPos(v.vertex);
				o.uv = v.uv;
				o.color = v.color;
				return o;
			}

			fixed4 frag(v2f i) : SV_Target {
				float d = tex2D(_MainTex, i.uv).a;
				float smooth = max(fwidth(d), 0.02 + _OutlineSoftness * 0.25);
				float bias = 0.5 - _FaceDilate * _ScaleRatioA * 0.5;
				float faceAlpha = smoothstep(bias - smooth, bias + smooth, d);
				fixed4 face = _FaceColor * i.color;

				float outlineEdge = bias - _OutlineWidth * _ScaleRatioA * 0.5;
				float outlineAlpha = smoothstep(outlineEdge - smooth, outlineEdge + smooth, d);
				fixed4 col = lerp(_OutlineColor * fixed4(1,1,1,i.color.a), face, faceAlpha);
				col.a = lerp(col.a, 0.0, 1.0 - outlineAlpha);
				col.a *= UnityGet2DClipping(i.worldPos.xy, _ClipRect);
				col.rgb *= col.a;
				return col;
			}
			ENDCG
		}
	}
}
