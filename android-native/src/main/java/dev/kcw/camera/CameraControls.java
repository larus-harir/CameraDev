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
    private TextView readout;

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
        if (session!=null && readout!=null) {
            previousId = session.lens.id();
            previousFacing = session.lens.info().getLensFacing();
            lastZoom = requestedZoom;
        }
        session = next;
        waitingShutter = null;
        ui.removeCallbacks(shutterDeadline);
        clearFocus();
        evId++;
        ui.removeCallbacks(applyZoom);
        zoomPosted = false;
        inFlight = false;
        ui.ruler.setVisibility(GONE);
        ui.zoom.removeAllViews();
        ui.zoomScroll.setVisibility(GONE);
        if (next == null) { readout = null; return; }
        ZoomState state = next.camera.getCameraInfo().getZoomState().getValue();
        if (lensChooser != null) {
            TextView button = ui.label(next.lens.physical() == null && next.lens.factor()==1 ?
                    "렌즈" : next.lens.title().replace("  ","\n"),12);
            button.setTextColor(Finder.GOLD);
            button.setOnClickListener(v -> lensChooser.run());
            ui.zoom.addView(button,ui.dp(52),ui.dp(48));
        }
        readout = null;
        if (state != null && next.lens.physical() == null && state.getMaxZoomRatio()>state.getMinZoomRatio()) {
            factor = next.lens.factor() > 0 ? next.lens.factor() : 1;
            min = state.getMinZoomRatio();
            max = state.getMaxZoomRatio();
            requestedZoom = state.getZoomRatio();
            readout = ui.label("",14);
            readout.setTextColor(Finder.GOLD);
            readout.setBackground(ui.round(0x17ffffff,24));
            readout.setOnClickListener(v -> zoom(1));
            readout.setOnTouchListener(this::drag);
            ui.zoom.addView(readout,ui.dp(67),ui.dp(48));
            // Keep stops fixed: a button labelled 2× always requests exactly that ratio.
            for (float stop : CameraSession.stops(min*factor,max*factor)) {
                TextView button = ui.label(format(stop),14);
                button.setTag(stop);
                button.setOnClickListener(v -> zoom(stop/factor));
                ui.zoom.addView(button,ui.dp(46),ui.dp(48));
            }
        }
        showZoom(state);
        if (readout!=null && previousFacing==next.lens.info().getLensFacing()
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

    static String format(float value) {
        return String.format(Locale.US,"%.2f",value).replaceAll("0+$","").replaceAll("[.]$","");
    }

    void showZoom(ZoomState state) {
        if (session == null || ui.zoom.getChildCount()==0) return;
        if (ui.tray.getVisibility() != VISIBLE) ui.zoomScroll.setVisibility(VISIBLE);
        if (state == null || readout == null) return;
        float current = state.getZoomRatio()*factor;
        readout.setText(format(current)+"× ↔");
        readout.setContentDescription("현재 "+format(current)+"배, 탭하면 기본 배율, 좌우로 밀어 조절");
        for (int i=0; i<ui.zoom.getChildCount(); i++) {
            TextView button = (TextView)ui.zoom.getChildAt(i);
            if (!(button.getTag() instanceof Float stop)) continue;
            boolean active = Math.abs(stop-current)<.005;
            button.setSelected(active);
            button.setTextColor(active ? Finder.GOLD : Finder.WHITE);
            button.setBackground(active ? ui.round(0x35ffb552,24) : null);
        }
    }

    static float slide(float initial, float travel, float low, float high) {
        return Math.max(low,Math.min(high,(float)(initial*Math.pow(2,travel))));
    }

    private boolean drag(View v, MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN -> {
                v.getParent().requestDisallowInterceptTouchEvent(true);
                dragging = false;
                dragStart = event.getRawX();
                scaleBase = requestedZoom;
            }
            case MotionEvent.ACTION_MOVE -> {
                float dx = event.getRawX()-dragStart;
                if (Math.abs(dx)>ui.dp(5)) dragging = true;
                if (dragging) zoom(slide(scaleBase,dx/ui.dp(96),min,max));
            }
            case MotionEvent.ACTION_UP -> { if (!dragging) v.performClick(); }
        }
        return true;
    }

    private void zoom(float ratio) {
        if (session == null || readout == null) return;
        requestedZoom = Math.max(min,Math.min(max,ratio));
        if (ui.tray.getVisibility()!=VISIBLE) ui.ruler.show(min*factor,max*factor,requestedZoom*factor);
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
