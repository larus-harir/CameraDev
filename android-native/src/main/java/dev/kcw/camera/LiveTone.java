package dev.kcw.camera;

import android.graphics.*;
import androidx.annotation.RequiresApi;

/** Preview equivalent of Recipe.finish. Input is already color transformed. */
@RequiresApi(33)
final class LiveTone {
    private final RuntimeShader shader = new RuntimeShader("""
        uniform shader source;
        uniform float2 bounds;
        uniform float4 zones;
        uniform float3 shadows;
        uniform float4 textureParams;
        half4 main(float2 xy) {
            half4 p = source.eval(xy);
            float3 weights = float3(0.2126,0.7152,0.0722);
            float x = dot(float3(p.rgb),weights);
            float lo = 1.0-x;
            float3 tone = lo*lo*(x*zones.x*2.0+shadows)
                        + x*x*(lo*zones.y*2.0+float3(zones.z,0.0,zones.w));
            float2 d = 2.0*xy/bounds-1.0;
            float r = dot(d,d)*0.5;
            float noise = fract(52.982*fract(dot(floor(xy),float2(0.06711,0.00584))))-0.5;
            float3 offset = (tone+noise*textureParams.y)/255.0+x*r*r*textureParams.z;
            return half4(clamp(float3(p.rgb)+offset,0.0,1.0),p.a);
        }
        """);

    RenderEffect effect(Recipe recipe,int w,int h,RenderEffect color) {
        Look look = recipe.look();
        float amount = recipe.strength()/100f;
        shader.setFloatUniform("bounds",w,h);
        shader.setFloatUniform("zones",look.shadows*amount,look.highlights*amount,look.lightR*amount,look.lightB*amount);
        shader.setFloatUniform("shadows",look.shadowR*amount,look.shadowG*amount,look.shadowB*amount);
        shader.setFloatUniform("textureParams",0f,look.grain*amount,look.vignette*.01f*amount,0f);
        return RenderEffect.createChainEffect(RenderEffect.createRuntimeShaderEffect(shader,"source"),color);
    }
}
