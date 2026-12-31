package dev.kcw.camera;

import android.graphics.*;
import androidx.exifinterface.media.ExifInterface;
import java.text.SimpleDateFormat;
import java.util.*;

/** Immutable shutter snapshot. All geometry below is in the viewer's orientation. */
record Recipe(Look look, int strength, boolean film, boolean frame, long time, int number) {
    static Bitmap sample(Bitmap input,Look style) {
        if (style==Look.CLEAN) return input;
        Bitmap output=input.copy(Bitmap.Config.ARGB_8888,true);
        new Recipe(style,100,style.film(),false,0,0).apply(output,null);
        return output;
    }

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

    // The precomputed curve and three rolling luminance rows use O(width)
    // working memory. The row above must survive the in-place output write.
    private void finish(Bitmap image) {
        int w=image.getWidth(), h=image.getHeight();
        float amount = Math.min(100,strength)/100f;
        Look.Tone tone=look.tone;
        float[] red=new float[256], green=new float[256], blue=new float[256];
        float[] grainGain=new float[256], radius=new float[w];
        for (int i=0; i<256; i++) {
            float x=i/255f, low=1-x;
            float shadow=low*low*amount, light=x*x*amount;
            float density=2*(shadow*x*tone.low() + light*low*tone.high());
            red[i]=density + shadow*tone.shadowR() + light*tone.lightR();
            green[i]=density + shadow*tone.shadowG();
            blue[i]=density + shadow*tone.shadowB() + light*tone.lightB();
            // Keep clean whites and avoid burying shadow detail under noise.
            grainGain[i]=look.grain*amount*(.36f + 2.56f*x*low);
        }
        for (int x=0; x<w; x++) {
            float dx=(2*x+1f)/w-1;
            radius[x]=dx*dx;
        }
        float orangeMix=amount*look.hue.orange(), leafMix=amount*look.hue.leaf();
        float blueMix=amount*look.hue.blue(), aquaMix=amount*look.hue.aqua();
        float detail=amount*look.detail, vignette=amount*look.vignette*.01f;
        int[] row=new int[w], next=new int[w];
        int[] above=new int[w+2], middle=new int[w+2], below=new int[w+2];
        read(image,row,middle,0);
        System.arraycopy(middle,0,above,0,middle.length);
        Grain field=look.grain>0 ? new Grain(w,h,look.scale) : null;
        int seed=197;
        for (int y=0; y<h; y++) {
            if (y+1<h) read(image,next,below,y+1);
            else System.arraycopy(middle,0,below,0,middle.length);
            if (field!=null) field.prepare(y);
            float dy=(2*y+1f)/h-1;
            for (int x=0; x<w; x++) {
                int p=row[x], v=middle[x+1];
                int r=(p>>16)&255, g=(p>>8)&255, b=p&255;
                float rad=(radius[x]+dy*dy)*.5f;
                float mean=(middle[x]+middle[x+2]+above[x+1]+below[x+1])*.25f;
                float edge=Math.max(-32,Math.min(32,v-mean));
                float change=edge*detail + v*rad*rad*vignette;
                if (field!=null) {
                    seed=seed*1664525+1013904223;
                    change+=grainGain[v]*((seed>>16)/65536f + field.at(x));
                }

                // Continuous, overlapping hue sectors. A neutral pixel has zero
                // weight in every sector. The orange sector is not a face mask.
                float warm=orangeMix*Math.max(0,Math.min(r-g,g-b));
                float leaf=leafMix*Math.max(0,g-Math.max(r,b));
                float sky=blueMix*Math.max(0,b-Math.max(r,g));
                float aqua=aquaMix*Math.max(0,Math.min(g,b)-r);
                int rr=clip(Math.round(r+change+red[v]+warm-.55f*leaf-.36f*sky-.35f*aqua));
                int gg=clip(Math.round(g+change+green[v]+.14f*warm+.45f*leaf-.55f*sky+.50f*aqua));
                int bb=clip(Math.round(b+change+blue[v]+.74f*warm-.52f*leaf+.77f*sky-.23f*aqua));
                row[x]=0xff000000 | (rr<<16) | (gg<<8) | bb;
            }
            image.setPixels(row,0,w,0,y,w,1);
            int[] tmp=row; row=next; next=tmp;
            tmp=above; above=middle; middle=below; below=tmp;
        }
    }

    private static void read(Bitmap image,int[] row,int[] luma,int y) {
        int w=row.length;
        image.getPixels(row,0,w,0,y,w,1);
        for (int x=0; x<w; x++) {
            int p=row[x];
            luma[x+1]=(54*((p>>16)&255)+183*((p>>8)&255)+19*(p&255))>>8;
        }
        luma[0]=luma[1];
        luma[w+1]=luma[w];
    }

    // A second, correlated noise layer gives each stock its own visible grain
    // size at print resolution. Interpolate the lattice to avoid square blocks.
    private static final class Grain {
        private float[] upper, lower;
        private final int[] cell;
        private final float[] phase;
        private final float frequency;
        private int line=-1, seed=89413;
        private float mix;

        Grain(int w,int h,float scale) {
            frequency=1f/Math.max(1.2f,scale*Math.max(1.6f,Math.min(w,h)/1300f));
            cell=new int[w];
            phase=new float[w];
            for (int x=0; x<w; x++) {
                cell[x]=(int)(x*frequency);
                phase[x]=x*frequency-cell[x];
            }
            upper=new float[cell[w-1]+2];
            lower=new float[upper.length];
            fill(lower);
        }

        private void fill(float[] values) {
            for (int i=0;i<values.length;i++) {
                seed=seed*1664525+1013904223;
                values[i]=(seed>>16)/65536f;
            }
        }

        void prepare(int y) {
            float position=y*frequency;
            if (line!=(int)position) {
                line=(int)position;
                float[] tmp=upper; upper=lower; lower=tmp;
                fill(lower);
            }
            mix=position-line;
        }

        float at(int x) {
            int i=cell[x];
            float t=phase[x];
            float a=upper[i]+t*(upper[i+1]-upper[i]);
            float b=lower[i]+t*(lower[i+1]-lower[i]);
            return a+mix*(b-a);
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
