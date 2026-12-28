Shader "SFBStandard" {
	Properties {
		_Color ("Color", Color) = (1,1,1,1)
		_MainTex ("Albedo", 2D) = "white" {}
		_Cutoff ("Alpha Cutoff", Range(0, 1)) = 0.5
		_Glossiness ("Smoothness", Range(0, 1)) = 0.5
		_GlossMapScale ("Smoothness Scale", Range(0, 1)) = 1
		[Enum(Metallic Alpha,0,Albedo Alpha,1)] _SmoothnessTextureChannel ("Smoothness texture channel", Float) = 0
		[Gamma] _Metallic ("Metallic", Range(0, 1)) = 0
		_MetallicGlossMap ("Metallic", 2D) = "white" {}
		[ToggleOff] _SpecularHighlights ("Specular Highlights", Float) = 1
		[ToggleOff] _GlossyReflections ("Glossy Reflections", Float) = 1
		_BumpScale ("Scale", Float) = 1
		[Normal] _BumpMap ("Normal Map", 2D) = "bump" {}
		_Parallax ("Height Scale", Range(0.005, 0.08)) = 0.02
		_ParallaxMap ("Height Map", 2D) = "black" {}
		_OcclusionStrength ("Strength", Range(0, 1)) = 1
		_OcclusionMap ("Occlusion", 2D) = "white" {}
		_EmissionColor ("Color", Color) = (0,0,0,1)
		_EmissionMap ("Emission", 2D) = "white" {}
		_DetailMask ("Detail Mask", 2D) = "white" {}
		_DetailAlbedoMap ("Detail Albedo x2", 2D) = "grey" {}
		_DetailNormalMapScale ("Scale", Float) = 1
		[Normal] _DetailNormalMap ("Normal Map", 2D) = "bump" {}
		[Enum(UV0,0,UV1,1)] _UVSec ("UV Set for secondary textures", Float) = 0
		[HideInInspector] _Mode ("__mode", Float) = 0
		[HideInInspector] _SrcBlend ("__src", Float) = 1
		[HideInInspector] _DstBlend ("__dst", Float) = 0
		[HideInInspector] _ZWrite ("__zw", Float) = 1
	}
	SubShader {
		Tags { "RenderType"="Opaque" "PerformanceChecks"="False" }
		LOD 300
		Blend [_SrcBlend] [_DstBlend]
		ZWrite [_ZWrite]

		CGPROGRAM
		#pragma target 3.0
		#pragma surface surf Standard fullforwardshadows keepalpha addshadow
		#pragma multi_compile_local _ _ALPHATEST_ON _ALPHABLEND_ON _ALPHAPREMULTIPLY_ON
		#pragma multi_compile_local _ _DETAIL_MULX2
		#pragma skip_variants FOG_EXP FOG_EXP2 DYNAMICLIGHTMAP_ON DIRLIGHTMAP_COMBINED
		#include "UnityCG.cginc"

		sampler2D _MainTex;
		sampler2D _MetallicGlossMap;
		sampler2D _BumpMap;
		sampler2D _OcclusionMap;
		sampler2D _EmissionMap;
		sampler2D _DetailAlbedoMap;

		fixed4 _Color;
		half _Cutoff;
		half _Mode;
		half _Glossiness;
		half _Metallic;
		half _BumpScale;
		half _OcclusionStrength;
		half4 _EmissionColor;

		struct Input {
			float2 uv_MainTex;
			float2 uv_BumpMap;
			float2 uv_DetailAlbedoMap;
			fixed4 color : COLOR;
		};

		void surf(Input IN, inout SurfaceOutputStandard o) {
			fixed4 c = tex2D(_MainTex, IN.uv_MainTex) * _Color * IN.color;
			#if defined(_DETAIL_MULX2)
				fixed3 detail = tex2D(_DetailAlbedoMap, IN.uv_DetailAlbedoMap).rgb;
				c.rgb *= detail * unity_ColorSpaceDouble.rgb;
			#endif
			c.rgb = max(c.rgb, 0.0);
			c.a = saturate(c.a);

			#if defined(_ALPHATEST_ON)
				clip(c.a - _Cutoff);
				o.Alpha = 1.0;
			#elif defined(_ALPHAPREMULTIPLY_ON)
				c.rgb *= c.a;
				o.Alpha = c.a;
			#elif defined(_ALPHABLEND_ON)
				o.Alpha = c.a;
			#else
				if (_Mode > 0.5 && _Mode < 1.5) {
					clip(c.a - _Cutoff);
					o.Alpha = 1.0;
				} else if (_Mode > 1.5 && _Mode < 2.5) {
					o.Alpha = c.a;
				} else if (_Mode > 2.5) {
					c.rgb *= c.a;
					o.Alpha = c.a;
				} else {
					o.Alpha = 1.0;
				}
			#endif

			fixed4 mg = tex2D(_MetallicGlossMap, IN.uv_MainTex);
			o.Albedo = saturate(c.rgb);
			o.Metallic = mg.r * _Metallic;
			o.Smoothness = _Glossiness * mg.a;
			o.Normal = UnpackScaleNormal(tex2D(_BumpMap, IN.uv_BumpMap), _BumpScale);
			o.Occlusion = lerp(1.0, tex2D(_OcclusionMap, IN.uv_MainTex).g, _OcclusionStrength);
			o.Emission = max(tex2D(_EmissionMap, IN.uv_MainTex).rgb * _EmissionColor.rgb, 0.0);
		}
		ENDCG
	}
	FallBack "Standard"
}
