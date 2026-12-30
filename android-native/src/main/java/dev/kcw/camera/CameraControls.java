package dev.kcw.camera;

import android.view.*;
import android.widget.*;
import androidx.camera.core.*;
import com.google.common.util.concurrent.ListenableFuture;
import java.util.*;
import java.util.concurrent.*;
import static android.view.View.*;

/** Gestures are tied to one live session. Superseded focus/EV responses cannot repaint a new one. */
final class CameraControls {
    private final Finder ui;
    private CameraSession session;
    private float requestedZoom;
    private int focusId, evId;
    private final Runnable hide = () -> clearFocus();
    private final Runnable applyZoom = () -> sendZoom();
    private boolean zoomPosted;
    private boolean inFlight;
    private int zoomId;
    private Runnable waitingShutter;
    private final Runnable shutterDeadline = this::releaseShutter;
    private String previousId;
    private int previousFacing = -1;
    private float lastZoom = 1;
    private float scaleBase;
    private float dragStart;
    private boolean dragging;
    Runnable lensChooser;
    private float factor = 1;
    private float min, max;
    private boolean zoomable;
    private final Runnable hold = this::openScale;

    CameraControls(Finder ui) {
        this.ui = ui;
        ScaleGestureDetector scale = new ScaleGestureDetector(ui.getContext(),
                new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScale(ScaleGestureDetector detector) {
                zoom(requestedZoom * detector.getScaleFactor());
                return true;
            }
        });
        scale.setQuickScaleEnabled(false);
        GestureDetector tap = new GestureDetector(ui.getContext(),
                new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent e) { return true; }
            @Override public boolean onSingleTapUp(MotionEvent e) {
                focus(e.getX(), e.getY());
                ui.preview.performClick();
                return true;
            }
        });
        ui.preview.setContentDescription("촬영 화면");
        ui.preview.setOnTouchListener((view,e) -> {
            scale.onTouchEvent(e);
            tap.onTouchEvent(e);
            return true;
        });
        ui.currentZoom.setOnTouchListener(this::drag);
        ui.currentZoom.setOnClickListener(v -> { openScale(); ui.ruler.release(); });
        ui.exposure.setContentDescription("노출 보정");
        ui.exposure.setOnSeekBarChangeListener(new Slider() {
            @Override public void changed(int progress) {
                if (session == null) return;
                ui.removeCallbacks(hide);
                ui.postDelayed(hide,4000);
                ExposureState state = session.camera.getCameraInfo().getExposureState();
                int index = progress + state.getExposureCompensationRange().getLower();
                int request = ++evId;
                ListenableFuture<Integer> result = session.camera.getCameraControl().setExposureCompensationIndex(index);
                result.addListener(() -> {
                    if (request != evId) return;
                    try { showExposure(state,result.get()); }
                    catch (Exception e) { showExposure(state,state.getExposureCompensationIndex()); }
                },ui::post);
            }
        });
    }

    abstract static class Slider implements SeekBar.OnSeekBarChangeListener {
        public void onProgressChanged(SeekBar bar,int value,boolean user) { if (user) changed(value); }
        public void onStartTrackingTouch(SeekBar bar) {}
        public void onStopTrackingTouch(SeekBar bar) {}
        abstract void changed(int value);
    }

    void bind(CameraSession next) {
        if (session!=null && zoomable) {
            previousId = session.lens.id();
            previousFacing = session.lens.info().getLensFacing();
            lastZoom = requestedZoom;
        }
        session = next;
        waitingShutter = null;
        ui.removeCallbacks(hold);
        ui.removeCallbacks(shutterDeadline);
        clearFocus();
        evId++;
        ui.removeCallbacks(applyZoom);
        zoomPosted = false;
        inFlight = false;
        ui.ruler.setVisibility(GONE);
        ui.currentZoom.setVisibility(GONE);
        ui.zoom.removeAllViews();
        ui.zoomScroll.setVisibility(GONE);
        if (next == null) { zoomable = false; return; }
        ZoomState state = next.camera.getCameraInfo().getZoomState().getValue();
        if (lensChooser != null) {
            TextView button = ui.label(next.lens.physical() == null && next.lens.factor()==1 ?
                    "렌즈" : next.lens.title().replace("  ","\n"),12);
            button.setTextColor(Finder.WHITE);
            button.setOnClickListener(v -> lensChooser.run());
            ui.zoom.addView(button,ui.dp(52),ui.dp(48));
        }
        zoomable = false;
        if (state != null && next.lens.physical() == null && state.getMaxZoomRatio()>state.getMinZoomRatio()) {
            factor = next.lens.factor() > 0 ? next.lens.factor() : 1;
            min = state.getMinZoomRatio();
            max = state.getMaxZoomRatio();
            requestedZoom = state.getZoomRatio();
            zoomable = true;
            buttons(min*factor,max*factor);
        } else if (next.lens.physical()!=null) {
            TextView auto = ui.label("기본",13);
            auto.setOnClickListener(v -> defaultLens.run());
            ui.zoom.addView(auto,ui.dp(52),ui.dp(48));
        }
        showZoom(state);
        if (zoomable && previousFacing==next.lens.info().getLensFacing()
                && next.lens.id().equals(previousId) && lastZoom!=requestedZoom) {
            zoom(lastZoom);
            ui.ruler.setVisibility(GONE);
        }
        previousId = null;
    }

    void afterZoom(Runnable shutter) {
        if (waitingShutter!=null) return;
        if (zoomPosted) {
            ui.removeCallbacks(applyZoom);
            sendZoom();
        }
        if (!inFlight) { shutter.run(); return; }
        // Allow the latest request to settle, but never lock capture behind a stalled HAL.
        waitingShutter = shutter;
        ui.postDelayed(shutterDeadline,180);
    }

    private void releaseShutter() {
        ui.removeCallbacks(shutterDeadline);
        Runnable next = waitingShutter;
        waitingShutter = null;
        if (next!=null) next.run();
    }

    Runnable defaultLens;
    static String diagnostic(float value) { return String.format(Locale.US,"%.3f",value); }

    static String format(float value) {
        return String.format(Locale.US,"%.1f",value).replaceFirst("[.]0$","");
    }

    void buttons(float low,float high) {
        for (float stop : CameraSession.stops(low,high)) {
            TextView button = ui.label(format(stop)+"×",13);
            button.setTag(stop);
            button.setContentDescription(format(stop)+"배, 길게 눌러 미세 조절");
            button.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                zoom(stop/factor,false);
            });
            button.setOnTouchListener(this::drag);
            ui.zoom.addView(button,ui.dp(47),ui.dp(46));
        }
    }

    void showZoom(ZoomState state) {
        if (session==null || ui.zoom.getChildCount()==0) return;
        ui.zoomScroll.setVisibility(VISIBLE);
        if (state!=null && zoomable) paintZoom(state.getZoomRatio()*factor);
    }

    void paintZoom(float current) {
        String value = format(current);
        boolean atStop = false;
        for (int i=0; i<ui.zoom.getChildCount(); i++) {
            TextView button = (TextView)ui.zoom.getChildAt(i);
            if (!(button.getTag() instanceof Float stop)) continue;
            boolean active = format(stop).equals(value);
            atStop |= active;
            if (active==button.isSelected() && button.getBackground()!=null) continue;
            button.setSelected(active);
            button.setTextColor(active ? 0xff121418 : Finder.WHITE);
            button.setBackground(ui.round(active ? Finder.WHITE : 0,24));
        }
        ui.currentZoom.setText(value+"×");
        ui.currentZoom.setVisibility(atStop ? GONE : VISIBLE);
    }

    private void openScale() {
        if (session==null || !zoomable) return;
        dragging = true;
        ui.zoom.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        ui.ruler.show(min*factor,max*factor,requestedZoom*factor);
        ui.ruler.hold();
    }

    static float slide(float initial, float travel, float low, float high) {
        return Math.max(low,Math.min(high,(float)(initial*Math.pow(2,travel))));
    }

    private boolean drag(View v, MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN -> {
                v.getParent().requestDisallowInterceptTouchEvent(true);
                dragging = false;
                ui.removeCallbacks(hold);
                ui.postDelayed(hold,340);
                dragStart = event.getRawX();
                scaleBase = requestedZoom;
            }
            case MotionEvent.ACTION_MOVE -> {
                float dx = event.getRawX()-dragStart;
                if (!dragging && Math.abs(dx)>ui.dp(5)) {
                    ui.removeCallbacks(hold);
                    dragging = true;
                }
                if (dragging) {
                    zoom(slide(scaleBase,dx/ui.dp(122),min,max));
                    ui.ruler.hold();
                }
            }
            case MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                ui.removeCallbacks(hold);
                if (!dragging && event.getActionMasked()==MotionEvent.ACTION_UP) v.performClick();
                ui.ruler.release();
            }
        }
        return true;
    }

    private void zoom(float ratio) { zoom(ratio,true); }

    private void zoom(float ratio,boolean fine) {
        if (session == null || !zoomable) return;
        requestedZoom = Math.max(min,Math.min(max,ratio));
        if (fine) ui.ruler.show(min*factor,max*factor,requestedZoom*factor);
        else ui.ruler.setVisibility(GONE);
        if (!zoomPosted) {
            zoomPosted = true;
            ui.postOnAnimation(applyZoom);
        }
    }

    private void sendZoom() {
        zoomPosted = false;
        CameraSession active = session;
        if (active == null) return;
        int request = ++zoomId;
        float target = requestedZoom;
        inFlight = true;
        ListenableFuture<Void> result = active.camera.getCameraControl().setZoomRatio(target);
        result.addListener(() -> {
            // CameraX cancels older futures when a newer ratio is sent.
            if (session!=active || request!=zoomId || zoomPosted) return;
            inFlight = false;
            try { result.get(); }
            catch (Exception e) {
                ZoomState state = active.camera.getCameraInfo().getZoomState().getValue();
                if (state != null) requestedZoom = state.getZoomRatio();
                showZoom(state);
                ui.removeCallbacks(shutterDeadline);
                waitingShutter = null;
                Toast.makeText(ui.getContext(),"배율을 적용할 수 없습니다",Toast.LENGTH_SHORT).show();
                return;
            }
            releaseShutter();
        },ui::post);
    }

    private void clearFocus() {
        focusId++;
        ui.removeCallbacks(hide);
        ui.overlay.x = -1;
        ui.overlay.invalidate();
        ui.ev.setVisibility(GONE);
    }

    private void focus(float x, float y) {
        if (session == null) return;
        clearFocus();
        CameraInfo info = session.camera.getCameraInfo();
        ExposureState exposure = info.getExposureState();
        if (exposure.isExposureCompensationSupported() && ui.counter.getVisibility() != VISIBLE) {
            ui.exposure.setMax(exposure.getExposureCompensationRange().getUpper()
                    - exposure.getExposureCompensationRange().getLower());
            showExposure(exposure,exposure.getExposureCompensationIndex());
            ui.ev.setVisibility(VISIBLE);
        }
        ui.postDelayed(hide,4000);
        MeteringPoint point = ui.preview.getMeteringPointFactory().createPoint(x,y);
        FocusMeteringAction action = new FocusMeteringAction.Builder(point)
                .setAutoCancelDuration(3,TimeUnit.SECONDS).build();
        if (!info.isFocusMeteringSupported(action)) return;
        boolean hasAF = info.isFocusMeteringSupported(new FocusMeteringAction.Builder(point,
                FocusMeteringAction.FLAG_AF).build());
        ui.overlay.x = x;
        ui.overlay.y = y;
        ui.overlay.focusColor = Finder.WHITE;
        ui.overlay.invalidate();
        int request = focusId;
        ListenableFuture<FocusMeteringResult> result = session.camera.getCameraControl().startFocusAndMetering(action);
        result.addListener(() -> {
            if (request != focusId) return;
            try {
                if (hasAF) ui.overlay.focusColor = result.get().isFocusSuccessful() ? Finder.GOLD : 0xffff826b;
            } catch (Exception e) { ui.overlay.x = -1; }
            ui.overlay.invalidate();
        },ui::post);
    }

    private void showExposure(ExposureState state,int index) {
        ui.exposure.setProgress(index - state.getExposureCompensationRange().getLower());
        ui.bias.setText(String.format(Locale.US,"EV %+.1f",index*state.getExposureCompensationStep().floatValue()));
    }
}
