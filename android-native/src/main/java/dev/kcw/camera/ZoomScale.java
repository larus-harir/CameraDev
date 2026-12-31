package dev.kcw.camera;

import android.content.Context;
import android.graphics.*;
import android.view.View;


/** A logarithmic ruler is visible only during a zoom gesture. */
final class ZoomScale extends View {
    private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float low, high, ratio;
    java.util.List<Float> stops=java.util.Collections.emptyList();
    private int accent;
    private boolean pending;
    private final Runnable hide = () -> setVisibility(GONE);

    ZoomScale(Context context) {
        super(context);
        pen.setTextAlign(Paint.Align.CENTER);
        pen.setTypeface(Typeface.create(Typeface.MONOSPACE,Typeface.BOLD));
        setVisibility(GONE);
    }

    void show(float min,float max,float value,int accent,boolean pending) {
        this.accent=accent;
        this.pending=pending;
        low = min;
        high = max;
        ratio = value;
        setVisibility(VISIBLE);
        invalidate();
        release();
    }

    void hold() { removeCallbacks(hide); }
    void release() {
        removeCallbacks(hide);
        postDelayed(hide,850);
    }

    @Override protected void onDraw(Canvas canvas) {
        float d = getResources().getDisplayMetrics().density;
        float middle = getWidth()/2f;
        pen.setTextSize(16*d);
        pen.setColor(accent);
        canvas.drawText((pending ? "→ " : "")+CameraControls.format(ratio)+"×",middle,21*d,pen);
        pen.setTextSize(10*d);
        pen.setStrokeWidth(d);
        for (int i=0;i<=40;i++) {
            float x = d*18 + (getWidth()-d*36)*i/40;
            pen.setColor(Finder.MUTED);
            canvas.drawLine(x,34*d,x,(i%10==0 ? 45 : 39)*d,pen);
        }
        float last = -100*d;
        for (float stop : stops) {
            float at = position(stop,d);
            if (at-last<32*d || getWidth()-d*18-at<32*d) continue;
            canvas.drawText(CameraControls.format(stop),at,58*d,pen);
            last = at;
        }
        canvas.drawText(CameraControls.format(high),position(high,d),58*d,pen);
        float x = position(ratio,d);
        pen.setStrokeWidth(3*d);
        pen.setColor(accent);
        canvas.drawLine(x,29*d,x,46*d,pen);
    }

    private float position(float value,float density) {
        return density*18 + (getWidth()-density*36)*(float)(Math.log(value/low)/Math.log(high/low));
    }
}
