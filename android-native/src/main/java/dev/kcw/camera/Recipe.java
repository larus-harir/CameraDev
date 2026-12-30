package dev.kcw.camera;

import android.graphics.*;
import androidx.exifinterface.media.ExifInterface;
import java.text.SimpleDateFormat;
import java.util.*;

/** Immutable shutter snapshot. All geometry below is in the viewer's orientation. */
record Recipe(Look look, int strength, boolean film, boolean frame, long time, int number) {
    boolean clean() { return !frame && (strength == 0 || look == Look.CLEAN); }

    void apply(Bitmap image, ExifInterface exif) {
        float[] matrix = look.matrix(strength);
        if (matrix != null) {
            // Only one full-sized bitmap. Each strip is read before overwriting it.
            Bitmap strip = Bitmap.createBitmap(image.getWidth(),64,Bitmap.Config.ARGB_8888);
            Canvas scratch = new Canvas(strip), canvas = new Canvas(image);
            Paint paint = new Paint();
            paint.setColorFilter(new ColorMatrixColorFilter(matrix));
            for (int y=0; y<image.getHeight(); y+=64) {
                scratch.drawBitmap(image,0,-y,paint);
                canvas.drawBitmap(strip,0,y,null);
            }
            strip.recycle();
            finish(image);
        }
        if (!frame) return;
        Canvas c = new Canvas(image);
        int angle = exif == null ? 0 : exif.getRotationDegrees();
        boolean rotated = angle%180 != 0;
        int w = rotated ? image.getHeight() : image.getWidth();
        int h = rotated ? image.getWidth() : image.getHeight();
        c.translate(image.getWidth()/2f,image.getHeight()/2f);
        if (exif != null && exif.isFlipped()) c.scale(-1,1);
        c.rotate(-angle);
        c.translate(-w/2f,-h/2f);
        drawFrame(c,w,h);
    }

    // Luma curve table + small-radius edge contrast and monochromatic grain.
    private void finish(Bitmap image) {
        int w = image.getWidth(), h = image.getHeight();
        float amount = strength/100f;
        float[] curve = new float[256], radius = new float[w];
        int[] red = new int[256], green = new int[256], blue = new int[256];
        for (int i=0; i<256; i++) {
            float x=i/255f, low=1-x;
            float shadow = low*low*amount, light = x*x*amount;
            curve[i] = shadow*x*look.shadows*2 + light*low*look.highlights*2;
            red[i] = Math.round(shadow*look.shadowR + light*look.lightR);
            green[i] = Math.round(shadow*look.shadowG);
            blue[i] = Math.round(shadow*look.shadowB + light*look.lightB);
        }
        for (int x=0; x<w; x++) {
            float dx = (2*x+1f)/w-1;
            radius[x] = dx*dx;
        }
        int[] row = new int[w], luma = new int[w];
        int seed = 197;
        for (int y=0; y<h; y++) {
            image.getPixels(row,0,w,0,y,w,1);
            for (int x=0; x<w; x++) {
                int p = row[x];
                luma[x] = (54*((p>>16)&255)+183*((p>>8)&255)+19*(p&255))>>8;
            }
            float dy = (2*y+1f)/h-1;
            for (int x=0; x<w; x++) {
                int p = row[x], v = luma[x];
                float r = (radius[x]+dy*dy)*.5f;
                float edge = v - (luma[Math.max(0,x-1)]+luma[Math.min(w-1,x+1)])*.5f;
                seed = seed*1664525+1013904223;
                int change = Math.round(curve[v] + amount*(edge*look.detail
                        + v*r*r*look.vignette*.01f + (seed>>16)*look.grain/65536f));
                row[x] = 0xff000000 | (clip(((p>>16)&255)+change+red[v])<<16)
                        | (clip(((p>>8)&255)+change+green[v])<<8) | clip((p&255)+change+blue[v]);
            }
            image.setPixels(row,0,w,0,y,w,1);
        }
    }

    private static int clip(int value) { return Math.min(255,Math.max(0,value)); }

    void drawFrame(Canvas c,int w,int h) {
        if (!frame) return;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float u = Math.min(w,h)/100f;
        p.setTypeface(Typeface.create(Typeface.MONOSPACE,Typeface.BOLD));
        String date = new SimpleDateFormat("yy MM dd",Locale.US).format(new Date(time));
        if (!film) {
            p.setTextSize(3.6f*u);
            p.setTextAlign(Paint.Align.RIGHT);
            p.setColor(0xffff963e);
            p.setShadowLayer(.45f*u,0,0,0xffa22d00);
            c.drawText("'"+date,w-4*u,h-4*u,p);
            return;
        }
        p.setColor(0xff141311);
        c.drawRect(0,0,w,4*u,p);
        c.drawRect(0,h-4*u,w,h,p);
        c.drawRect(0,0,4*u,h,p);
        c.drawRect(w-4*u,0,w,h,p);
        p.setColor(0xffded9ca);
        for (float y=5*u; y<h-7*u; y+=5*u) {
            for (float left : new float[]{u,w-3*u})
                c.drawRoundRect(left,y,left+2*u,y+2.6f*u,.42f*u,.42f*u,p);
        }
        p.setTextSize(2.35f*u);
        p.setColor(0xffffb54a);
        c.drawText("UNTITLED   ◆   "+look.label.toUpperCase(Locale.US),4*u,3*u,p);
        c.drawText(date,4*u,h-u,p);
        p.setTextAlign(Paint.Align.RIGHT);
        c.drawText(String.format(Locale.US,"%02d  ▶",number),w-4*u,h-u,p);
    }
}
