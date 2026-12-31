package dev.kcw.camera;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import java.util.Locale;

/** Non-intercepting focus reticle. Touch arbitration stays with PreviewView. */
final class Meter extends View {
    private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float d;
    private float x,y,trackX,trackY,offset;
    private int color,topInset;
    private boolean adjustable, dragging;
    private String label;
    private final Runnable fade = () -> animate().alpha(0).setDuration(220)
            .withEndAction(() -> setVisibility(INVISIBLE)).start();

    Meter(Context c) {
        super(c);
        d=getResources().getDisplayMetrics().density;
        pen.setStrokeCap(Paint.Cap.ROUND);
        pen.setTextAlign(Paint.Align.CENTER);
        pen.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        setVisibility(INVISIBLE);
    }

    void show(float px,float py,boolean canAdjust,int bottom,int top) {
        reset();
        color=Finder.WHITE;
        adjustable=canAdjust;
        topInset=top;
        x=px;
        y=py;
        trackX=x+(x+78*d<getWidth()?48:-48)*d;
        trackY=Math.min(Math.max(top+55*d,y),getHeight()-bottom-55*d);
        trackY=Math.max(55*d,trackY);
        offset=0;
        setVisibility(VISIBLE);
        setAlpha(.65f);
        animate().alpha(1).setDuration(100).start();
        rest();
    }

    void reset() {
        removeCallbacks(fade);
        animate().cancel();
        dragging=false;
        setVisibility(INVISIBLE);
    }

    void rest() {
        dragging=false;
        removeCallbacks(fade);
        postDelayed(fade,2900);
        invalidate();
    }

    void result(boolean ok) {
        color=ok ? Finder.GOLD : 0xffff806b;
        invalidate();
    }

    boolean hit(float px,float py) {
        return isShown() && adjustable && ((Math.abs(px-trackX)<30*d && Math.abs(py-trackY)<64*d)
                || (Math.abs(px-x)<30*d && Math.abs(py-y)<32*d));
    }

    void value(int index,int min,int max,float step,boolean active) {
        if (active) {
            removeCallbacks(fade);
            animate().cancel();
            setAlpha(1);
            dragging=true;
            label=String.format(Locale.US,"EV %+.1f",index*step);
        }
        offset=-42*d*index/Math.max(1,index>0 ? max : -min);
        invalidate();
    }

    @Override protected void onDraw(Canvas c) {
        pen.setColor(color);
        pen.setStyle(Paint.Style.STROKE);
        pen.setStrokeWidth(1.65f*d);
        pen.setShadowLayer(3*d,0,d,0x99000000);
        float r=20*d;
        for(int i=0;i<4;i++) {
            c.drawLine(x-r,y-r,x-r+11*d,y-r,pen);
            c.drawLine(x-r,y-r,x-r,y-r+11*d,pen);
            c.rotate(90,x,y);
        }
        if (!adjustable) return;
        pen.setColor(Finder.GOLD);
        float sy=trackY+offset;
        if (dragging) {
            pen.setStrokeWidth(1.2f*d);
            if (offset>-34*d) c.drawLine(trackX,trackY-48*d,trackX,sy-14*d,pen);
            if (offset<34*d) c.drawLine(trackX,sy+14*d,trackX,trackY+48*d,pen);
            float center=Math.max(42*d,Math.min(getWidth()-42*d,x));
            float base=trackY-80*d>topInset ? trackY-64*d : trackY+69*d;
            pen.setStyle(Paint.Style.FILL);
            pen.setColor(0xca111314);
            c.drawRoundRect(center-37*d,base-15*d,center+37*d,base+9*d,12*d,12*d,pen);
            pen.setColor(Finder.WHITE);
            pen.setTextSize(12*d);
            c.drawText(label,center,base+d,pen);
        }
        pen.setStyle(Paint.Style.FILL);
        pen.setColor(Finder.GOLD);
        pen.setStrokeWidth(1.7f*d);
        c.drawCircle(trackX,sy,5*d,pen);
        for (int i=0;i<8;i++) {
            c.drawLine(trackX,sy+8*d,trackX,sy+11*d,pen);
            c.rotate(45,trackX,sy);
        }
    }
}
