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
    final TextView digital, film, filter, currentZoom, logo;
    final Switch frame;
    final LinearLayout stocks;
    static final int INK=0xff20252a, SILVER=0xffe2e6e7, COPPER=0xffffac71, BLUE=0xff2556bb, BROWN=0xff211f1d;
    static final String CAMERA_ICON = "M3 7h4l2-3h6l2 3h4v13H3zM16 13a4 4 0 1 1-8 0a4 4 0 1 1 8 0";
    static final String VIDEO = "M3 6h12v12H3zM15 10l6-4v12l-6-4";
    int accent() { return filmMode ? COPPER : BLUE; }
    int ink() { return filmMode ? WHITE : INK; }
    int body() { return filmMode ? BROWN : SILVER; }
    private boolean overImage;
    private boolean themed;
    private boolean previousFilm;
    private boolean previousWide;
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
        logo = label("Untitled",22);
        logo.setTypeface(Typeface.create("serif",Typeface.BOLD_ITALIC));
        logo.setLetterSpacing(-.04f);
        logo.setFocusable(false);
        digital = label("DIGITAL",12);
        film = label("FILM",12);
        filter = label("",13);
        filter.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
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
        photo = new IconButton();
        movie = new IconButton();
        modes = row();
        stocks = row();
        stocks.setPadding(dp(3),dp(3),dp(3),dp(3));
        stocks.addView(digital,dp(76),dp(38));
        stocks.addView(film,dp(59),dp(38));
        modes.addView(stocks,WRAP_CONTENT,WRAP_CONTENT);
        modes.addView(filter,dp(159),dp(44));
        addView(modes);
        zoom = row();
        zoom.setBackground(round(GLASS,26));
        zoomScroll = scroll(zoom);
        stage.addView(zoomScroll);
        currentZoom = label("",13);
        currentZoom.setBackground(round(GLASS,16));
        currentZoom.setVisibility(GONE);
        stage.addView(currentZoom,at(dp(68),dp(30),BOTTOM|CENTER_HORIZONTAL,0));
        ruler = new ZoomScale(context);
        ruler.setBackground(round(0xff161719,12));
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
                new int[]{0xea141516,0xff121314}));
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
        frame = new Switch(context);
        frame.setSwitchPadding(dp(5));
        frame.setTextColor(WHITE);
        frame.setTextSize(11);
        line.addView(frame,dp(113),dp(48));
        tray.addView(line,MATCH_PARENT,dp(48));
        tray.setVisibility(GONE);
        addView(tray);
        tray.setClickable(true);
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
        logo.setRotation(horizontalScreen ? -90 : 0);
        logo.setTextSize(horizontalScreen ? 14 : 20);
        bottom.setOrientation(orientation);
        modes.setOrientation(orientation);
        stocks.setOrientation(orientation);
        for (TextView stock : new TextView[]{digital,film})
            stock.getLayoutParams().width = dp(horizontalScreen ? 60 : stock==film ? 62 : 77);
        for (View button : new View[]{flash,ratio,logo,photo,movie,more}) {
            top.addView(button,horizontalScreen ? new LinearLayout.LayoutParams(MATCH_PARENT,0,button==logo ? 1.4f : 1)
                    : new LinearLayout.LayoutParams(0,dp(46),button==logo ? 1.88f : 1));
        }
        for (View view : new View[]{recent,shutter,flip}) {
            if (bottom.getChildCount() > 0) bottom.addView(new Space(getContext()),new LinearLayout.LayoutParams(0,0,1));
            int size = dp(view == shutter ? 82 : 50);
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
            int major = Math.max(w,h), minor = Math.min(w,h);
            int header = dp(side ? 62 : 56), footer = dp(side ? 168 : 152);
            // Leave the shutter outside the image. In wide mode float the top tools on the scene.
            boolean wide = !side && aspect > 1.6f;
            if (wide) header = 0;
            overImage = wide;
            theme();
            logo.setTextSize(side ? 14 : minor<dp(350) ? 17 : 21);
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
            LayoutParams modeBox = side ? at(dp(72),WRAP_CONTENT,END|CENTER_VERTICAL,0)
                    : at(Math.min(dp(400),minor),dp(54),BOTTOM|CENTER_HORIZONTAL,0);
            if (side) modeBox.setMarginEnd(dp(96));
            else modeBox.bottomMargin = dp(96);
            modes.setLayoutParams(modeBox);
            filter.getLayoutParams().width = side ? dp(70) : Math.min(dp(400),minor)-dp(162);
            filter.getLayoutParams().height = dp(side ? 92 : 46);
            filter.setTextSize(side ? 11 : minor<dp(350) ? 13 : 15);
            styleTitle();
            zoomScroll.setLayoutParams(at(WRAP_CONTENT,dp(46),BOTTOM|CENTER_HORIZONTAL,0));
            LayoutParams drawer = at(side ? length : MATCH_PARENT,dp(124),BOTTOM,0);
            if (side) drawer.setMarginStart(header+gap);
            else drawer.bottomMargin=footer;
            tray.setLayoutParams(drawer);
            positionZoom();
            if (onGeometry != null) post(onGeometry);
        }
        super.onMeasure(width,height);
    }

    void setMode(boolean video, boolean recording) {
        int selected = overImage ? WHITE : ink();
        int passive = overImage ? 0xffc0c1c2 : filmMode ? 0xffaaa39b : 0xff6e777e;
        icon((IconButton)photo,CAMERA_ICON,"사진",video ? passive : selected);
        icon((IconButton)movie,VIDEO,"동영상",video ? selected : passive);
        int bg = overImage || filmMode ? 0x32ffffff : 0x200e2240;
        photo.setBackground(video ? null : round(bg,14));
        movie.setBackground(video ? round(bg,14) : null);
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

    void positionZoom() {
        if (zoomScroll.getLayoutParams()==null || tray.getLayoutParams()==null) return;
        int offset = dp(10);
        if (overlay.recipe!=null && overlay.recipe.frame()) offset=dp(filmMode ? 21 : 36);
        if (tray.getVisibility()==VISIBLE) {
            int gap=0;
            if (lastWidth>0) {
                LayoutParams box=(LayoutParams)stage.getLayoutParams();
                gap=landscape ? (lastHeight-box.height)/2 : lastHeight-dp(152)-box.topMargin-box.height;
            }
            offset=Math.max(offset,dp(132)-Math.max(0,gap));
        }
        if (((LayoutParams)zoomScroll.getLayoutParams()).bottomMargin==offset) return;
        ((LayoutParams)zoomScroll.getLayoutParams()).bottomMargin=offset;
        ((LayoutParams)ruler.getLayoutParams()).bottomMargin=offset+dp(49);
        ((LayoutParams)currentZoom.getLayoutParams()).bottomMargin=offset+dp(48);
        zoomScroll.requestLayout();
        currentZoom.requestLayout();
        ruler.requestLayout();
    }

    private void theme() {
        if (themed && previousWide==overImage && previousFilm==filmMode) return;
        themed=true;
        previousWide=overImage;
        previousFilm=filmMode;
        setBackgroundColor(body());
        int text = overImage ? WHITE : ink();
        top.setBackgroundColor(overImage ? 0x80000000 : Color.TRANSPARENT);
        icon(more,MORE,"촬영 설정",text);
        icon(flip,FLIP,"전면·후면 전환",ink());
        flip.setBackground(round(filmMode ? 0xff393531 : 0xffcbd1d4,27));
        ratio.setTextColor(text);
        logo.setTextColor(text);
        stocks.setBackground(round(filmMode ? 0xff121110 : 0xffc7cdd0,13));
        for (TextView mode : new TextView[]{digital,film}) {
            boolean chosen = (mode==film)==filmMode;
            mode.setSelected(chosen);
            mode.setLetterSpacing(.04f);
            mode.setTypeface(Typeface.create("sans-serif-medium",Typeface.BOLD));
            mode.setBackground(chosen ? round(filmMode ? COPPER : 0xfffbfdff,10) : null);
            mode.setTextColor(chosen ? (filmMode ? BROWN : BLUE) : filmMode ? 0xffbfb7ac : 0xff434c54);
        }
        filter.setTextColor(ink());
        filter.setTypeface(Typeface.create(filmMode ? "serif" : "sans-serif-medium",
                filmMode ? Typeface.BOLD_ITALIC : Typeface.NORMAL));
        int bright=filmMode ? COPPER : 0xff92c2ff;
        android.content.res.ColorStateList tint=android.content.res.ColorStateList.valueOf(bright);
        strength.setThumbTintList(tint);
        strength.setProgressTintList(tint);
        frame.setThumbTintList(new android.content.res.ColorStateList(
                new int[][]{{android.R.attr.state_checked},{}},new int[]{bright,0xffacaeb0}));
        frame.setTrackTintList(android.content.res.ColorStateList.valueOf(0xff646464));
        setMode(shutter.video,shutter.recording);
    }

    int toolColor(boolean enabled) {
        return overImage ? (enabled ? COPPER : WHITE) : enabled ? accent() : ink();
    }

    void showLook(Look look, int value) {
        boolean raw = look == Look.CLEAN;
        if (!raw) filmMode=look.film();
        theme();
        activeLook = look;
        styleTitle();
        filter.setContentDescription("스타일 " + look.label);
        frame.setText(filmMode ? "테두리" : "날짜");
        strength.setEnabled(!raw);
        strength.setProgress(raw ? 0 : value);
        amount.setText(raw ? "원본" : value+"%");
        for (int i=0;i<samples.getChildCount();i++) {
            TextView item=(TextView)samples.getChildAt(i);
            Look sample=(Look)item.getTag();
            boolean selected=look==sample;
            item.setVisibility(sample==Look.CLEAN || sample.film()==filmMode ? VISIBLE : GONE);
            item.setSelected(selected);
            item.setTextColor(selected ? 0xff121313 : WHITE);
            item.setBackground(selected ? round(filmMode ? COPPER : 0xffa6ceff,9) : null);
        }
    }

    private void styleTitle() {
        String name=activeLook.label;
        filter.setText(name+(landscape ? "\n" : "   ")+(tray.getVisibility()==VISIBLE ? "⌄" : "⌃"));
        GradientDrawable chip=round(activeLook.swatch,filmMode ? 2 : 8);
        chip.setSize(dp(14),dp(14));
        filter.setCompoundDrawablesWithIntrinsicBounds(landscape ? null : chip,landscape ? chip : null,null,null);
        filter.setCompoundDrawablePadding(dp(4));
        int inset = landscape ? 0 : Math.max(dp(6),
                (filter.getLayoutParams().width - dp(25) - (int)filter.getPaint().measureText(filter.getText().toString()))/2);
        filter.setPadding(inset,0,inset,0);
    }

    void samples(java.util.function.Consumer<Look> choose) {
        for (Look look : Look.values()) {
            TextView item = label(look.label,11);
            item.setTag(look);
            item.setContentDescription(look.label);
            item.setPadding(0,dp(5),0,dp(3));
            item.setCompoundDrawablePadding(dp(4));
            item.setOnClickListener(v -> choose.accept(look));
            samples.addView(item,dp(88),dp(72));
        }
        swatches(null);
    }

    // Snapshot only on opening. The TextureView bitmap precedes the layer's color effect.
    void swatches(Bitmap scene) {
        int w=dp(76), h=dp(42);
        Bitmap small=null;
        if (scene!=null) small=android.media.ThumbnailUtils.extractThumbnail(scene,w,h);
        for (int i=0;i<samples.getChildCount();i++) {
            TextView item=(TextView)samples.getChildAt(i);
            Look look=(Look)item.getTag();
            Drawable swatch;
            if (small!=null) {
                swatch=new BitmapDrawable(getResources(),small);
                float[] matrix=look.matrix(100);
                if (matrix!=null) swatch.setColorFilter(new ColorMatrixColorFilter(matrix));
            } else {
                GradientDrawable bar=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                        new int[]{0xff1a1c22,look.swatch,0xfff9efe2});
                bar.setSize(w,h);
                bar.setCornerRadius(dp(5));
                swatch=bar;
            }
            item.setCompoundDrawablesWithIntrinsicBounds(null,swatch,null,null);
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
        private LinearGradient cap;
        private int finish = -1;
        @Override protected void onSizeChanged(int w,int h,int oldW,int oldH) { cap=null; }
        Shutter(Context c) { super(c); setFocusable(true); }
        @Override protected void onDraw(Canvas c) {
            float x = getWidth()/2f, y = getHeight()/2f;
            float d=getResources().getDisplayMetrics().density;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(filmMode ? 0xff0c0c0b : 0xffaab2b6);
            c.drawCircle(x,y,40*d,paint);
            paint.setStrokeWidth(1.2f*d);
            for(int i=0;i<60;i++) {
                boolean mark=i%5==0;
                paint.setColor(i==0 ? accent() : filmMode ? 0xff93887a : 0xff565f63);
                c.drawLine(x,y-39*d,x,y-(mark ? 34:37)*d,paint);
                c.rotate(6,x,y);
            }
            paint.setColor(0xff111315);
            c.drawCircle(x,y,33*d,paint);
            if (recording) {
                paint.setColor(0xffff664a);
                c.drawRoundRect(x-14*d,y-14*d,x+14*d,y+14*d,6*d,6*d,paint);
            } else {
                int surface = video ? 2 : filmMode ? 1 : 0;
                if (cap==null || finish!=surface) {
                    finish=surface;
                    cap=new LinearGradient(0,y-30*d,0,y+30*d,video ? 0xffff8566 : filmMode ? 0xffffe0b9 : 0xffffffff,
                            video ? 0xffcb3028 : filmMode ? 0xffe99253 : 0xffc6cfd6,Shader.TileMode.CLAMP);
                }
                paint.setShader(cap);
                c.drawCircle(x,y,(isPressed()?26:30)*d,paint);
                paint.setShader(null);
                paint.setStyle(Paint.Style.STROKE);
                paint.setColor(0x91ffffff);
                c.drawCircle(x,y,(isPressed()?25:29)*d,paint);
                if (!filmMode && !video) {
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(BLUE);
                    c.drawCircle(x,y,4*d,paint);
                }
            }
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
