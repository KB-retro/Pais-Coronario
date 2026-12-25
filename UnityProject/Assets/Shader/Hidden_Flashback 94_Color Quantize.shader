// Reconstructed 1:1 from Crow Country PC DXBC via HLSLcc (GLES3 compatible)
Shader "Hidden/Flashback 94/Color Quantize"
{
    Properties
    {
        _MainTex ("Render Input", 2D) = "white" {}
        _ColorSteps ("Color Steps", Int) = 256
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
            int _ColorSteps;

            fixed4 frag(v2f_img i) : SV_Target
            {
                float steps = floor((float)_ColorSteps + 0.5);
                float stepSize = 1.0 / max(steps, 1.0);
                float4 col = tex2D(_MainTex, i.uv);
                return floor(col / stepSize + 0.5) * stepSize;
            }
            ENDCG
        }
    }
}
