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
        uniform float4 textureParams;
        half4 main(float2 xy) {
            half4 p = source.eval(xy);
            float3 weights = float3(0.2126,0.7152,0.0722);
            float x = dot(float3(p.rgb),weights);
            float lo = 1.0-x;
            float tone = lo*lo*(x*zones.x*2.0+lo*zones.y*0.35)
                       + x*x*(lo*zones.z*2.0+x*zones.w*0.35)+(x-0.5)*textureParams.x;
            float2 d = 2.0*xy/bounds-1.0;
            float r = dot(d,d)*0.5;
            float noise = fract(52.982*fract(dot(floor(xy),float2(0.06711,0.00584))))-0.5;
            float offset = (tone+noise*textureParams.y)/255.0+x*r*r*textureParams.z;
            return half4(clamp(float3(p.rgb)+offset,0.0,1.0),p.a);
        }
        """);

    RenderEffect effect(Recipe recipe,int w,int h,RenderEffect color) {
        Look look = recipe.look();
        float amount = recipe.strength()/100f;
        shader.setFloatUniform("bounds",w,h);
        shader.setFloatUniform("zones",look.shadows*amount,look.blacks*amount,look.highlights*amount,look.whites*amount);
        shader.setFloatUniform("textureParams",look.dehaze*amount,look.grain*amount,look.vignette*.01f*amount,0f);
        return RenderEffect.createChainEffect(RenderEffect.createRuntimeShaderEffect(shader,"source"),color);
    }
}
