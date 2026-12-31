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
        uniform float4 sectors;
        uniform float4 textureParams;
        const float3 weights = float3(54.0,183.0,19.0)/256.0;
        float lightAt(float2 xy) {
            float2 safe=clamp(xy,float2(0.5),bounds-0.5);
            return dot(float3(source.eval(safe).rgb),weights);
        }
        float noiseAt(float2 xy) {
            return fract(52.982*fract(dot(xy,float2(0.06711,0.00584))))-0.5;
        }
        half4 main(float2 xy) {
            half4 p=source.eval(xy);
            float3 c=float3(p.rgb);
            float x=dot(c,weights);
            float lo=1.0-x;
            float3 tone=lo*lo*(x*zones.x*2.0+shadows)
                        +x*x*(lo*zones.y*2.0+float3(zones.z,0.0,zones.w));
            float warm=sectors.x*max(0.0,min(c.r-c.g,c.g-c.b));
            float leaf=sectors.y*max(0.0,c.g-max(c.r,c.b));
            float sky=sectors.z*max(0.0,c.b-max(c.r,c.g));
            float aqua=sectors.w*max(0.0,min(c.g,c.b)-c.r);
            float3 hue=float3(warm-.55*leaf-.36*sky-.35*aqua,
                              .14*warm+.45*leaf-.55*sky+.50*aqua,
                              .74*warm-.52*leaf+.77*sky-.23*aqua);
            float2 d=2.0*xy/bounds-1.0;
            float rad=dot(d,d)*0.5;
            float mean=(lightAt(xy+float2(1,0))+lightAt(xy-float2(1,0))
                       +lightAt(xy+float2(0,1))+lightAt(xy-float2(0,1)))*0.25;
            float edge=clamp(x-mean,-32.0/255.0,32.0/255.0);
            float grain=0.0;
            if (textureParams.y>0.0) {
                float fine=noiseAt(floor(xy));
                float coarse=noiseAt(floor(xy*textureParams.w)+float2(7,29));
                grain=(fine+.65*coarse)*textureParams.y*(.36+2.56*x*lo);
            }
            float3 grade=c+hue+(tone+grain)/255.0+x*rad*rad*textureParams.z+edge*textureParams.x;
            return half4(clamp(grade,0.0,1.0),p.a);
        }
        """);

    RenderEffect effect(Recipe recipe,int w,int h,RenderEffect color) {
        Look look=recipe.look();
        Look.Tone tone=look.tone;
        Look.Hue hue=look.hue;
        float amount=Math.min(100,recipe.strength())/100f;
        shader.setFloatUniform("bounds",w,h);
        shader.setFloatUniform("zones",tone.low()*amount,tone.high()*amount,
                tone.lightR()*amount,tone.lightB()*amount);
        shader.setFloatUniform("shadows",tone.shadowR()*amount,tone.shadowG()*amount,tone.shadowB()*amount);
        shader.setFloatUniform("sectors",hue.orange()*amount,hue.leaf()*amount,
                hue.blue()*amount,hue.aqua()*amount);
        shader.setFloatUniform("textureParams",look.detail*amount,look.grain*amount,
                look.vignette*.01f*amount,1f/Math.max(1.2f,look.scale*Math.max(1.6f,Math.min(w,h)/1300f)));
        return RenderEffect.createChainEffect(RenderEffect.createRuntimeShaderEffect(shader,"source"),color);
    }
}
