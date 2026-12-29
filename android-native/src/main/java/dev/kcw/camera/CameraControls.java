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
        session = next;
        clearFocus();
        evId++;
        ui.removeCallbacks(applyZoom);
        zoomPosted = false;
        ui.zoom.removeAllViews();
        ui.zoomScroll.setVisibility(GONE);
        if (next == null) return;
        ZoomState state = next.camera.getCameraInfo().getZoomState().getValue();
        if (state == null || next.lens.physical() != null) return;
        List<Float> stops = CameraSession.stops(state.getMinZoomRatio(),state.getMaxZoomRatio());
        requestedZoom = state.getZoomRatio();
        for (float stop : stops) {
            TextView button = ui.label("",14);
            button.setTag(stop);
            button.setOnClickListener(v -> zoom(stop));
            ui.zoom.addView(button,ui.dp(54),ui.dp(48));
        }
        showZoom(state);
    }

    void showZoom(ZoomState state) {
        if (state == null || ui.zoom.getChildCount() == 0) return;
        if (ui.tray.getVisibility() != VISIBLE) ui.zoomScroll.setVisibility(VISIBLE);
        float current = state.getZoomRatio();
        int selected = 0;
        for (int i=0; i<ui.zoom.getChildCount(); i++) {
            if ((float)ui.zoom.getChildAt(i).getTag() <= current + .001f) selected = i;
        }
        for (int i=0; i<ui.zoom.getChildCount(); i++) {
            TextView button = (TextView)ui.zoom.getChildAt(i);
            boolean active = selected == i;
            float ratio = active ? current : (float)button.getTag();
            String label = ratio == (int)ratio ? String.valueOf((int)ratio) : String.format(Locale.US,"%.1f",ratio);
            button.setText(active ? label + "×" : label);
            button.setTextColor(active ? Finder.GOLD : Finder.WHITE);
            button.setSelected(active);
            button.setBackground(active ? ui.round(0x38ffffff,28) : null);
            button.setContentDescription("배율 " + button.getTag() + "배" + (active ? ", 현재 " + label + "배" : ""));
        }
    }

    private void zoom(float ratio) {
        if (session == null || ui.zoom.getChildCount() == 0) return;
        ZoomState state = session.camera.getCameraInfo().getZoomState().getValue();
        if (state == null) return;
        requestedZoom = Math.max(state.getMinZoomRatio(), Math.min(state.getMaxZoomRatio(),ratio));
        if (!zoomPosted) {
            zoomPosted = true;
            ui.postOnAnimation(applyZoom);
        }
    }

    private void sendZoom() {
        zoomPosted = false;
        CameraSession active = session;
        if (active == null) return;
        float target = requestedZoom;
        ListenableFuture<Void> result = active.camera.getCameraControl().setZoomRatio(target);
        result.addListener(() -> {
            if (session != active || target != requestedZoom) return;
            try { result.get(); }
            catch (Exception e) {
                ZoomState state = active.camera.getCameraInfo().getZoomState().getValue();
                if (state != null) requestedZoom = state.getZoomRatio();
            }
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
