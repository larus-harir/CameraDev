package dev.kcw.camera;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import androidx.camera.view.PreviewView;
import androidx.core.graphics.PathParser;

import static android.view.Gravity.*;
import static android.view.ViewGroup.LayoutParams.*;

/** The preview bounds also define CameraX's ViewPort. Opening a panel never resizes it. */
final class Finder extends FrameLayout {
    static final int WHITE = 0xfff7f6f1, GOLD = 0xffffb552, MUTED = 0xffb7b8bb, GLASS = 0xb018191a;
    static final String FLIP = "M3 10a9 9 0 0 1 15.8 -4L21 9m0 -6v6h-6M21 14a9 9 0 0 1 -15.8 4L3 15m0 6v-6h6M15 12a3 3 0 1 1 -6 0a3 3 0 1 1 6 0";
    static final String FLASH = "M14.5 2L5 13h6l-1.5 9L19 10h-6z";
    static final String OFF = "M3 3l18 18M9 8l-4 5h6l-1.5 9 5.5-7M11 6l3.5-4-1.5 8h6l-2 2.5";
    static final String FILTER = "M17 8a5 5 0 1 1-10 0a5 5 0 1 1 10 0M13 15a5 5 0 1 1-10 0a5 5 0 1 1 10 0M21 15a5 5 0 1 1-10 0a5 5 0 1 1 10 0";
    static final String MORE = "M3 7h3m5 0h10M3 17h10m5 0h3M11 7a2.5 2.5 0 1 1-5 0a2.5 2.5 0 1 1 5 0M18 17a2.5 2.5 0 1 1-5 0a2.5 2.5 0 1 1 5 0";
    static final String ALBUM = "M5 3h14q2 0 2 2v14q0 2-2 2H5q-2 0-2-2V5q0-2 2-2M3 17l6-6 7 7m-3-3 3-3 5 5M17 8a1.5 1.5 0 1 1-3 0a1.5 1.5 0 1 1 3 0";
    static final String MIC = "M15 5v7a3 3 0 1 1-6 0V5a3 3 0 1 1 6 0M5 11v1a7 7 0 0 0 14 0v-1M12 19v3";
    final PreviewView preview;
    final FrameLayout stage;
    final LinearLayout top, bottom, modes, zoom, tray, samples, ev;
    final HorizontalScrollView zoomScroll, sampleScroll;
    final Overlay overlay;
    final ZoomScale ruler;
    final Shutter shutter;
    final IconButton flash, more, flip;
    final TextView digital, film, filter, frame;
    boolean filmMode;
    final TextView ratio, photo, movie, amount, bias, status, counter;
    final SeekBar strength, exposure;
    final ImageView recent;
    final View blink;
    Runnable onGeometry;
    private boolean landscape;
    private LiveTone tone;
    private boolean useMatrixOnly;
    private Look activeLook = Look.CLEAN;
    private float aspect = 4f / 3;
    private int lastWidth, lastHeight;

    Finder(Context context) {
        super(context);
        setBackgroundColor(0xff0c0d0e);
        stage = new FrameLayout(context);
        addView(stage);
        preview = new PreviewView(context);
        preview.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);
        preview.setScaleType(PreviewView.ScaleType.FILL_CENTER);
        stage.addView(preview,fill());
        overlay = new Overlay(context);
        stage.addView(overlay,fill());
        blink = new View(context);
        blink.setBackgroundColor(Color.BLACK);
        blink.setAlpha(0);
        stage.addView(blink,fill());

        top = row();
        addView(top);
        flash = new IconButton();
        icon(flash,OFF,"플래시 끔",WHITE);
        ratio = label("3:4",15);
        digital = label("DIGITAL",12);
        film = label("FILM",12);
        filter = label("",13);
        filter.setTypeface(Typeface.create("monospace",Typeface.BOLD));
        filter.setTextColor(GOLD);
        filter.setBackground(round(0xff282621,7));
        more = new IconButton();
        icon(more,MORE,"촬영 설정",WHITE);
        bottom = row();
        addView(bottom);
        recent = new ImageView(context);
        recent.setScaleType(ImageView.ScaleType.CENTER_CROP);
        recent.setBackground(round(0xff242526,13));
        recent.setClipToOutline(true);
        recent.setContentDescription("최근 촬영 열기");
        recent.setImageDrawable(new Symbol(ALBUM,WHITE));
        recent.setScaleType(ImageView.ScaleType.CENTER);
        shutter = new Shutter(context);
        flip = new IconButton();
        flip.setBackground(round(0xff242526,32));
        icon(flip,FLIP,"전면·후면 전환",WHITE);
        photo = label("사진",15);
        movie = label("동영상",15);
        modes = row();
        modes.addView(filter,dp(154),dp(44));
        modes.addView(photo,dp(64),dp(48));
        modes.addView(movie,dp(64),dp(48));
        addView(modes);
        zoom = row();
        zoom.setBackground(round(GLASS,26));
        zoomScroll = scroll(zoom);
        stage.addView(zoomScroll);
        ruler = new ZoomScale(context);
        ruler.setBackground(round(0xd8161719,12));
        LayoutParams scale = at(dp(288),dp(66),BOTTOM|CENTER_HORIZONTAL,0);
        scale.bottomMargin = dp(66);
        stage.addView(ruler,scale);
        ev = row();
        ev.setBackground(round(0xd8161719,24));
        bias = label("EV 0",13);
        exposure = new SeekBar(context);
        ev.addView(bias,dp(86),dp(48));
        ev.addView(exposure,dp(146),dp(48));
        ev.setVisibility(GONE);
        stage.addView(ev,at(dp(232),dp(48),TOP|CENTER_HORIZONTAL,12));
        tray = row();
        tray.setOrientation(LinearLayout.VERTICAL);
        tray.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xb3101010,0xff101112}));
        samples = row();
        sampleScroll = scroll(samples);
        sampleScroll.setFillViewport(true);
        tray.addView(sampleScroll,MATCH_PARENT,dp(76));
        LinearLayout line = row();
        amount = label("",13);
        strength = new SeekBar(context);
        line.addView(amount,dp(62),dp(48));
        line.addView(strength,new LinearLayout.LayoutParams(0,dp(48),1));
        line.setPadding(dp(8),0,dp(12),0);
        frame = label("",12);
        line.addView(frame,dp(80),dp(48));
        tray.addView(line,MATCH_PARENT,dp(48));
        tray.setVisibility(GONE);
        stage.addView(tray,at(MATCH_PARENT,WRAP_CONTENT,BOTTOM,0));
        counter = label("",19);
        counter.setBackground(round(GLASS,24));
        counter.setVisibility(GONE);
        stage.addView(counter,at(dp(114),dp(44),TOP|CENTER_HORIZONTAL,10));
        status = label("카메라 준비 중",15);
        status.setBackground(round(0xdf202124,16));
        status.setPadding(dp(22),dp(14),dp(22),dp(14));
        addView(status,at(WRAP_CONTENT,WRAP_CONTENT,CENTER,0));
        arrangeBars(false);
    }

    int dp(float size) { return Math.round(size * getResources().getDisplayMetrics().density); }
    private LayoutParams fill() { return new LayoutParams(MATCH_PARENT,MATCH_PARENT); }

    private LayoutParams at(int w, int h, int gravity, int margin) {
        LayoutParams lp = new LayoutParams(w,h,gravity);
        lp.topMargin = lp.bottomMargin = dp(margin);
        return lp;
    }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(getContext());
        row.setGravity(CENTER);
        return row;
    }

    private HorizontalScrollView scroll(LinearLayout child) {
        HorizontalScrollView scroll = new HorizontalScrollView(getContext());
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.addView(child);
        return scroll;
    }

    GradientDrawable round(int color,int radius) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(radius));
        return bg;
    }

    TextView label(String text, int size) {
        TextView view = new TextView(getContext());
        view.setGravity(CENTER);
        view.setTextColor(WHITE);
        view.setTextSize(size);
        view.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        view.setText(text);
        view.setFocusable(true);
        return view;
    }

    // CameraTheme uses platform widgets. This control draws the entire icon and text itself.
    @android.annotation.SuppressLint("AppCompatCustomView")
    final class IconButton extends TextView {
        Symbol symbol;
        IconButton() {
            super(Finder.this.getContext());
            setFocusable(true);
            setTextSize(10);
            setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        }

        @Override protected void onDraw(Canvas c) {
            if (symbol == null) return;
            Paint p = getPaint();
            p.setColor(getCurrentTextColor());
            p.setTextAlign(Paint.Align.CENTER);
            int line = length() == 0 ? 0 : getLineHeight() + dp(1);
            int x = getWidth()/2, y = (getHeight()-line)/2;
            symbol.setBounds(x-dp(12),y-dp(12),x+dp(12),y+dp(12));
            symbol.draw(c);
            if (line > 0) c.drawText(getText().toString(),x,y+dp(13)-p.ascent(),p);
        }
    }

    void icon(IconButton view, String path, String title, int color) {
        view.setContentDescription(title);
        view.setTextColor(color);
        view.symbol = new Symbol(path,color);
        view.invalidate();
    }

    private void arrangeBars(boolean horizontalScreen) {
        top.removeAllViews();
        bottom.removeAllViews();
        int orientation = horizontalScreen ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL;
        top.setOrientation(orientation);
        bottom.setOrientation(orientation);
        modes.setOrientation(orientation);
        for (View button : new View[]{flash,ratio,digital,film,more}) {
            top.addView(button,horizontalScreen ? new LinearLayout.LayoutParams(MATCH_PARENT,0,1)
                    : new LinearLayout.LayoutParams(0,dp(44),button==digital ? 1.4f : 1));
        }
        for (View view : new View[]{recent,shutter,flip}) {
            if (bottom.getChildCount() > 0) bottom.addView(new Space(getContext()),new LinearLayout.LayoutParams(0,0,1));
            int size = dp(view == shutter ? 80 : 50);
            bottom.addView(view,size,size);
        }
        bottom.setPadding(dp(9),dp(9),dp(9),dp(9));
    }

    void aspect(float next) {
        if (next == aspect) return;
        aspect = next;
        lastWidth = 0;
        requestLayout();
    }

    @Override protected void onMeasure(int width, int height) {
        int w = MeasureSpec.getSize(width) - getPaddingLeft() - getPaddingRight();
        int h = MeasureSpec.getSize(height) - getPaddingTop() - getPaddingBottom();
        if (w > 0 && h > 0 && (lastWidth != w || lastHeight != h)) {
            lastWidth = w;
            lastHeight = h;
            boolean side = w > h;
            if (landscape != side) arrangeBars(side);
            landscape = side;
            styleTitle();
            int major = Math.max(w,h), minor = Math.min(w,h);
            int header = dp(side ? 62 : 52), footer = dp(side ? 160 : 144);
            // Leave the shutter outside the image. In wide mode float the top tools on the scene.
            boolean wide = !side && aspect > 1.6f;
            if (wide) header = 0;
            top.setBackgroundColor(wide ? 0x6b000000 : Color.TRANSPARENT);
            int available = Math.max(1,major-header-footer);
            int length = Math.min(Math.round(minor*aspect),available);
            int breadth = Math.max(1,Math.round(length/aspect));
            int gap = (available - length)/2;
            LayoutParams box = side ? at(length,breadth,START|CENTER_VERTICAL,0)
                    : at(breadth,length,TOP|CENTER_HORIZONTAL,0);
            if (side) box.setMarginStart(header + gap);
            else box.topMargin = header + gap;
            stage.setLayoutParams(box);
            top.setLayoutParams(side ? at(dp(62),MATCH_PARENT,START,0) : at(MATCH_PARENT,dp(52),TOP,0));
            ((LayoutParams)ev.getLayoutParams()).topMargin = dp(wide ? 58 : 12);
            ((LayoutParams)counter.getLayoutParams()).topMargin = dp(wide ? 58 : 10);
            bottom.setLayoutParams(side ? at(dp(96),Math.min(minor,dp(340)),END|CENTER_VERTICAL,0)
                    : at(Math.min(minor,dp(340)),dp(96),BOTTOM|CENTER_HORIZONTAL,0));
            LayoutParams modeBox = side ? at(dp(64),WRAP_CONTENT,END|CENTER_VERTICAL,0)
                    : at(WRAP_CONTENT,dp(48),BOTTOM|CENTER_HORIZONTAL,0);
            if (side) modeBox.setMarginEnd(dp(96));
            else modeBox.bottomMargin = dp(96);
            modes.setLayoutParams(modeBox);
            filter.getLayoutParams().width = dp(side ? 62 : Math.min(157,Math.max(105,(int)(minor/getResources().getDisplayMetrics().density)-143)));
            filter.getLayoutParams().height = dp(side ? 90 : 40);
            filter.setTextSize(side ? 11 : 13);
            for (TextView button : new TextView[]{photo,movie}) {
                button.setTextSize(side ? 13 : 15);
                button.getLayoutParams().width = dp(64);
            }
            zoomScroll.setLayoutParams(at(WRAP_CONTENT,dp(48),BOTTOM|CENTER_HORIZONTAL,12));
            if (onGeometry != null) post(onGeometry);
        }
        super.onMeasure(width,height);
    }

    void setMode(boolean video, boolean recording) {
        photo.setTextColor(video ? MUTED : GOLD);
        movie.setTextColor(video ? GOLD : MUTED);
        photo.setSelected(!video);
        movie.setSelected(video);
        modes.setVisibility(recording ? INVISIBLE : VISIBLE);
        shutter.video = video;
        shutter.recording = recording;
        shutter.setContentDescription(recording ? "녹화 종료" : video ? "녹화 시작" : "사진 촬영");
        shutter.invalidate();
    }

    void previewColor(float[] matrix) {
        ColorMatrixColorFilter color = matrix == null ? null : new ColorMatrixColorFilter(matrix);
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            RenderEffect effect = color == null ? null : RenderEffect.createColorFilterEffect(color);
            if (effect!=null && android.os.Build.VERSION.SDK_INT>=33 && overlay.recipe!=null
                    && preview.getWidth()>0 && preview.getHeight()>0 && !useMatrixOnly) {
                try {
                    if (tone==null) tone = new LiveTone();
                    effect = tone.effect(overlay.recipe,preview.getWidth(),preview.getHeight(),effect);
                } catch (RuntimeException incompatibleShader) { useMatrixOnly = true; }
            }
            preview.setRenderEffect(effect);
        } else if (color == null) {
            preview.setLayerType(LAYER_TYPE_NONE,null);
        } else {
            Paint paint = new Paint();
            paint.setColorFilter(color);
            preview.setLayerType(LAYER_TYPE_HARDWARE,paint);
            preview.setLayerPaint(paint);
        }
    }

    void showLook(Look look, int value) {
        boolean raw = look == Look.CLEAN;
        if (!raw) filmMode = look.film();
        digital.setSelected(!filmMode);
        film.setSelected(filmMode);
        for (TextView mode : new TextView[]{digital,film}) {
            mode.setBackground(mode.isSelected() ? round(0xff352b20,8) : null);
            mode.setTextColor(mode.isSelected() ? GOLD : MUTED);
        }
        activeLook = look;
        styleTitle();
        filter.setContentDescription("스타일 " + look.label);
        frame.setText(filmMode ? "필름 테두리" : "날짜 각인");
        strength.setEnabled(!raw);
        strength.setProgress(raw ? 0 : value);
        amount.setText(raw ? "원본" : value + "%");
        for (int i = 0; i < samples.getChildCount(); i++) {
            TextView item = (TextView) samples.getChildAt(i);
            Look sample = (Look)item.getTag();
            item.setVisibility(sample==Look.CLEAN || sample.film()==filmMode ? VISIBLE : GONE);
            item.setSelected(look == sample);
            item.setTextColor(item.isSelected() ? GOLD : WHITE);
            item.setBackground(item.isSelected() ? round(0x3affd388,12) : null);
        }
    }

    private void styleTitle() {
        String text = activeLook.shortName;
        if (landscape) text = text.replace("  ","\n").replace("Lightroom","LR 01");
        filter.setText(text + (landscape ? "\n" : "  ")+(tray.getVisibility()==VISIBLE ? "▾" : "▴"));
    }

    void samples(java.util.function.Consumer<Look> choose) {
        // A small common scene makes differences in shadow and highlight tint visible.
        int w = dp(56), h = dp(40);
        Bitmap scene = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(scene);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(0,0,0,h,new int[]{0xff80a9c9,0xfff4dac1,0xffc18872},null,Shader.TileMode.CLAMP));
        c.drawPaint(p);
        p.setShader(null);
        p.setColor(0xfffff2d8);
        c.drawCircle(w*.67f,h*.42f,h*.14f,p);
        p.setColor(0xff657d79);
        c.drawOval(-w*.5f,h*.48f,w*.8f,h*1.6f,p);
        p.setColor(0xff38484c);
        c.drawOval(w*.2f,h*.64f,w*1.5f,h*1.5f,p);
        for (Look look : Look.values()) {
            TextView item = label(look==Look.LIGHTROOM ? "Lightroom" : look.label,12);
            item.setTag(look);
            item.setContentDescription(look.label);
            item.setPadding(0,dp(6),0,dp(4));
            BitmapDrawable swatch = new BitmapDrawable(getResources(),scene);
            float[] matrix = look.matrix(100);
            if (matrix!=null) swatch.setColorFilter(new ColorMatrixColorFilter(matrix));
            item.setCompoundDrawablesWithIntrinsicBounds(null,swatch,null,null);
            item.setCompoundDrawablePadding(dp(4));
            item.setOnClickListener(v -> choose.accept(look));
            samples.addView(item,dp(80),dp(72));
        }
    }

    final class Symbol extends Drawable {
        private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path shape;
        Symbol(String path,int color) {
            shape = PathParser.createPathFromPathData(path);
            pen.setStyle(Paint.Style.STROKE);
            pen.setStrokeWidth(1.65f);
            pen.setStrokeJoin(Paint.Join.ROUND);
            pen.setStrokeCap(Paint.Cap.ROUND);
            pen.setColor(color);
        }
        @Override public int getIntrinsicWidth() { return dp(24); }
        @Override public int getIntrinsicHeight() { return dp(24); }
        @Override public void draw(Canvas c) {
            c.save();
            c.translate(getBounds().left,getBounds().top);
            c.scale(getBounds().width()/24f,getBounds().height()/24f);
            c.drawPath(shape,pen);
            c.restore();
        }
        @Override public void setAlpha(int a) { pen.setAlpha(a); }
        @Override public void setColorFilter(ColorFilter f) { pen.setColorFilter(f); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    final class Shutter extends View {
        boolean video, recording;
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        Shutter(Context c) { super(c); setFocusable(true); }
        @Override protected void onDraw(Canvas c) {
            float x = getWidth()/2f, y = getHeight()/2f;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(3));
            paint.setColor(filmMode ? GOLD : WHITE);
            c.drawCircle(x,y,dp(37),paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(video ? 0xffff584e : WHITE);
            if (recording) c.drawRoundRect(x-dp(15),y-dp(15),x+dp(15),y+dp(15),dp(5),dp(5),paint);
            else c.drawCircle(x,y,dp(isPressed() ? 27 : 31),paint);
        }
        @Override protected void drawableStateChanged() { super.drawableStateChanged(); invalidate(); }
    }

    final class Overlay extends View {
        final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
        boolean grid;
        Recipe recipe;
        float x = -1,y;
        int focusColor;
        Overlay(Context c) { super(c); }
        @Override protected void onDraw(Canvas c) {
            if (recipe != null) recipe.drawFrame(c,getWidth(),getHeight());
            pen.setStyle(Paint.Style.FILL);
            if (grid) {
                pen.setColor(0x70ffffff);
                pen.setStrokeWidth(1);
                for (int i = 1; i < 3; i++) {
                    float a = getWidth()*i/3f,b = getHeight()*i/3f;
                    c.drawLine(a,0,a,getHeight(),pen);
                    c.drawLine(0,b,getWidth(),b,pen);
                }
            }
            if (x >= 0) {
                pen.setStyle(Paint.Style.STROKE);
                pen.setColor(focusColor);
                pen.setStrokeWidth(dp(1.5f));
                float r = dp(26);
                c.drawRoundRect(x-r,y-r,x+r,y+r,dp(7),dp(7),pen);
            }
        }
    }
}
