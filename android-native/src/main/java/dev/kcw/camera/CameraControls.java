package dev.kcw.camera;

import android.view.*;
import android.widget.*;
import androidx.camera.core.*;
import com.google.common.util.concurrent.ListenableFuture;
import java.util.*;
import java.util.concurrent.TimeUnit;
import static android.view.View.*;

/** One desired field of view for all gestures, one owner per pointer stream. */
final class CameraControls {
    interface SwitchLens { boolean change(int index,float field); }
    private final Finder ui;
    private final float slop;
    private Camera camera;
    private ZoomTrack track;
    private ZoomTrack.Band active;
    private int facing=-1;
    private float desired=1, gestureStart, startX, startY, span;
    private boolean multi, moved, dragging, nearMeter, changingExposure;
    private int focusId, zoomId, evId, ev, initialEv, evLow, evHigh;
    private float evStep;
    private boolean zoomPosted, zoomPending, evPosted, evPending;
    private Runnable waitingShutter;
    private final Runnable timeout=this::releaseShutter;
    private final Runnable applyZoom=this::sendZoom;
    private final Runnable applyEv=this::sendExposure;
    private final Runnable hold=this::openScale;
    private SwitchLens switchLens;
    private boolean canSwitch=true;

    CameraControls(Finder ui) {
        this.ui=ui;
        slop=ViewConfiguration.get(ui.getContext()).getScaledTouchSlop();
        ui.preview.setContentDescription("촬영 화면");
        ui.preview.setOnTouchListener(this::touch);
        ui.preview.setOnClickListener(v -> focus(v.getWidth()/2f,v.getHeight()/2f));
        ui.currentZoom.setOnTouchListener(this::drag);
        ui.currentZoom.setOnClickListener(v -> {
            if (camera==null) return;
            // A tap is a peek, never the start of a drag or a new zoom request.
            ui.ruler.show(canSwitch ? track.low : active.low(),canSwitch ? track.high : active.high(),
                    desired,ui.accent(),false);
        });
    }

    abstract static class Slider implements SeekBar.OnSeekBarChangeListener {
        public void onProgressChanged(SeekBar bar,int value,boolean user) { if (user) changed(value); }
        public void onStartTrackingTouch(SeekBar bar) {}
        public void onStopTrackingTouch(SeekBar bar) {}
        abstract void changed(int value);
    }

    private boolean touch(View v, MotionEvent e) {
        if (camera==null) return true;
        float x=e.getX(), y=e.getY();
        switch(e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN -> {
                multi=moved=changingExposure=false;
                startX=x; startY=y;
                nearMeter=ui.meter.hit(x,y);
                initialEv=ev;
            }
            case MotionEvent.ACTION_POINTER_DOWN -> {
                multi=true;
                moved=false;
                changingExposure=false;
                ui.meter.reset();
                span=distance(e);
                gestureStart=desired;
            }
            case MotionEvent.ACTION_POINTER_UP -> {
                // A remaining finger must not refocus at the end of a pinch.
                span=0;
                if (e.getPointerCount()==2) finishZoom();
                else if (e.getPointerCount()==3) {
                    int a=(e.getActionIndex()+1)%3, b=(a+1)%3;
                    span=(float)Math.hypot(e.getX(a)-e.getX(b),e.getY(a)-e.getY(b));
                    gestureStart=desired;
                }
            }
            case MotionEvent.ACTION_MOVE -> {
                if (multi) {
                    if (e.getPointerCount()==2 && span>0) {
                        float next=distance(e);
                        if (next>slop && (moved || Math.abs(next-span)>slop)) {
                            moved=true;
                            float target=gestureStart*next/span;
                            zoom(target,false);
                            // Reverse immediately at the hardware endpoints.
                            if (target>=(canSwitch ? track.high : active.high()) || target<=(canSwitch ? track.low : active.low())) {
                                span=next; gestureStart=desired;
                            }
                        }
                    }
                } else {
                    float dy=startY-y, dx=x-startX;
                    if (Math.hypot(dx,dy)>slop) moved=true;
                    if (moved && nearMeter && !changingExposure && Math.abs(dy)>Math.abs(dx)) {
                        changingExposure=true;
                    }
                    if (changingExposure) exposure(exposureIndex(initialEv,dy,ui.dp(58),evStep,evLow,evHigh),true);
                }
            }
            case MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (changingExposure) ui.meter.rest();
                else if (!multi && !moved && e.getActionMasked()==MotionEvent.ACTION_UP) focus(x,y);
                if (multi && e.getActionMasked()==MotionEvent.ACTION_CANCEL) cancelZoom();
                changingExposure=multi=false;
            }
        }
        return true;
    }

    private float distance(MotionEvent e) {
        return (float)Math.hypot(e.getX(1)-e.getX(0),e.getY(1)-e.getY(0));
    }

    static int exposureIndex(int start,float rise,float pixelsPerStop,float step,int low,int high) {
        if (step<=0 || !Float.isFinite(step)) return start;
        return Math.max(low,Math.min(high,start+Math.round(rise/(pixelsPerStop*step))));
    }

    void detach() {
        camera=null;
        dragging=multi=changingExposure=moved=false;
        waitingShutter=null;
        ui.removeCallbacks(hold);
        ui.removeCallbacks(timeout);
        ui.removeCallbacks(applyZoom);
        ui.removeCallbacks(applyEv);
        ui.meter.reset();
        focusId++; evId++; zoomId++;
        zoomPosted=zoomPending=evPosted=evPending=false;
        ui.ruler.setVisibility(GONE);
        ui.currentZoom.setVisibility(GONE);
        ui.zoom.removeAllViews();
        ui.zoomScroll.setVisibility(GONE);
    }

    void bind(Camera camera,int side,ZoomTrack track,ZoomTrack.Band band,SwitchLens change,float requested) {
        this.camera=camera;
        this.track=track;
        this.switchLens=change;
        active=band;
        if (facing!=side) desired=1;
        facing=side;
        desired=active.clamp(requested>0 ? requested : desired);
        CameraInfo info=camera.getCameraInfo();
        ExposureState state=info.getExposureState();
        ev=state.getExposureCompensationIndex();
        evLow=state.getExposureCompensationRange().getLower();
        evHigh=state.getExposureCompensationRange().getUpper();
        evStep=state.isExposureCompensationSupported() ? state.getExposureCompensationStep().floatValue() : 0;
        configureStops(true);
        ZoomState current=info.getZoomState().getValue();
        if (current!=null && active.high()>active.low() && Math.abs(current.getZoomRatio()-active.local(desired))>.0001f)
            queueZoom();
    }

    void configureStops(boolean switching) {
        if (camera==null) return;
        canSwitch=switching;
        ui.zoom.removeAllViews();
        List<Float> stops=switching ? track.stops() : CameraSession.stops(active.low(),active.high());
        ui.ruler.stops=stops;
        int count=stops.size();
        int width=Math.min(ui.dp(50),Math.max(ui.dp(40),ui.stage.getWidth()/Math.max(1,count)));
        for (float stop:stops) {
            TextView button=ui.label(format(stop)+"×",13);
            button.setTag(stop);
            button.setContentDescription(format(stop)+"배, 좌우로 밀어 미세 조절");
            button.setOnClickListener(v -> {
                if (camera==null) return;
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                zoom(stop,false);
                finishZoom();
            });
            button.setOnTouchListener(this::drag);
            ui.zoom.addView(button,width,ui.dp(48));
        }
        ui.zoomScroll.setVisibility(count==0 ? GONE : VISIBLE);
        paintZoom(desired);
    }

    static String diagnostic(float value) { return String.format(Locale.US,"%.3f",value); }
    static String format(float value) {
        int tenths=Math.round(value*10);
        return tenths%10==0 ? Integer.toString(tenths/10) : tenths/10+"."+tenths%10;
    }

    void showZoom(ZoomState state) {
        if (camera==null || state==null || zoomPosted || zoomPending || dragging || multi) return;
        if (active.high()>active.low()) {
            desired=active.clamp(state.getZoomRatio()*active.factor());
            paintZoom(desired);
        }
    }

    private void paintZoom(float current) {
        String value=format(current);
        boolean atStop=false;
        for (int i=0;i<ui.zoom.getChildCount();i++) {
            TextView button=(TextView)ui.zoom.getChildAt(i);
            boolean selected=format((float)button.getTag()).equals(value);
            atStop|=selected;
            if (selected==button.isSelected() && button.getBackground()!=null) continue;
            button.setSelected(selected);
            button.setTextColor(selected ? ui.accent() : Finder.WHITE);
            button.setBackground(ui.round(selected ? 0xff202222 : 0,24));
        }
        ui.currentZoom.setText(value+"×");
        ui.currentZoom.setVisibility(atStop || ui.zoom.getChildCount()==0 || dragging ? GONE : VISIBLE);
    }

    private void openScale() {
        if (camera==null) return;
        dragging=true;
        ui.zoom.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        zoom(desired,true);
    }

    static float slide(float initial,float travel,float low,float high) {
        return Math.max(low,Math.min(high,(float)(initial*Math.pow(2,travel))));
    }

    private boolean drag(View v,MotionEvent e) {
        if (camera==null) return true;
        switch(e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN -> {
                v.getParent().requestDisallowInterceptTouchEvent(true);
                dragging=false;
                ui.removeCallbacks(hold);
                ui.postDelayed(hold,320);
                startX=e.getRawX();
                gestureStart=desired;
            }
            case MotionEvent.ACTION_MOVE -> {
                float dx=e.getRawX()-startX;
                if (!dragging && Math.abs(dx)>slop) {
                    ui.removeCallbacks(hold);
                    dragging=true;
                }
                if (dragging) {
                    float min=canSwitch ? track.low : active.low();
                    float max=canSwitch ? track.high : active.high();
                    float target=slide(gestureStart,dx/ui.dp(112),min,max);
                    zoom(target,true);
                    if (target==min || target==max) {
                        startX=e.getRawX(); gestureStart=target;
                    }
                }
            }
            case MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                ui.removeCallbacks(hold);
                boolean wasDrag=dragging;
                dragging=false;
                if (e.getActionMasked()==MotionEvent.ACTION_CANCEL) cancelZoom();
                else if (wasDrag) finishZoom();
                else v.performClick();
                ui.ruler.release();
            }
        }
        return true;
    }

    private void zoom(float field,boolean ruler) {
        float bounded=Math.max(track.low,Math.min(track.high,field));
        desired=canSwitch ? track.resolve(bounded).clamp(bounded) : active.clamp(bounded);
        paintZoom(active.clamp(desired));
        if (ruler) {
            ui.ruler.show(canSwitch ? track.low : active.low(),canSwitch ? track.high : active.high(),desired,ui.accent(),active.clamp(desired)!=desired);
            ui.ruler.hold();
        } else ui.ruler.setVisibility(GONE);
        if (active.high()>active.low()) queueZoom();
    }

    private void finishZoom() {
        if (camera==null) return;
        ZoomTrack.Band target=track.resolve(desired);
        if (canSwitch && target!=active) {
            if (switchLens.change(target.lens(),desired)) return;
            cancelZoom();
        }
        paintZoom(desired);
    }

    private void cancelZoom() {
        desired=active.clamp(desired);
        paintZoom(desired);
    }

    private void queueZoom() {
        if (zoomPosted) return;
        zoomPosted=true;
        ui.postOnAnimation(applyZoom);
    }

    private void sendZoom() {
        zoomPosted=false;
        if (camera==null) return;
        int id=++zoomId;
        zoomPending=true;
        ListenableFuture<Void> result=camera.getCameraControl().setZoomRatio(active.local(desired));
        result.addListener(() -> {
            if (camera==null || id!=zoomId || zoomPosted) return;
            zoomPending=false;
            try { result.get(); }
            catch (Exception e) {
                ZoomState state=camera.getCameraInfo().getZoomState().getValue();
                if (state!=null) desired=active.clamp(state.getZoomRatio()*active.factor());
                paintZoom(desired);
                failed("배율을 적용할 수 없습니다");
                return;
            }
            settle();
        },ui::post);
    }

    private void exposure(int index,boolean dragging) {
        ui.meter.value(index,evLow,evHigh,evStep,dragging);
        if (ev==index) return;
        ev=index;
        if (evPosted) return;
        evPosted=true;
        ui.postOnAnimation(applyEv);
    }

    private void sendExposure() {
        evPosted=false;
        if (camera==null) return;
        int id=++evId;
        evPending=true;
        ListenableFuture<Integer> result=camera.getCameraControl().setExposureCompensationIndex(ev);
        result.addListener(() -> {
            if (camera==null || id!=evId || evPosted) return;
            evPending=false;
            try { ev=result.get(); }
            catch (Exception e) {
                ev=camera.getCameraInfo().getExposureState().getExposureCompensationIndex();
                failed("노출 보정을 적용할 수 없습니다");
            }
            ui.meter.value(ev,evLow,evHigh,evStep,false);
            settle();
        },ui::post);
    }

    private void failed(String message) {
        waitingShutter=null;
        ui.removeCallbacks(timeout);
        Toast.makeText(ui.getContext(),message,Toast.LENGTH_SHORT).show();
    }

    void afterControls(Runnable shutter) {
        if (waitingShutter!=null) return;
        if (zoomPosted) { ui.removeCallbacks(applyZoom); sendZoom(); }
        if (evPosted) { ui.removeCallbacks(applyEv); sendExposure(); }
        waitingShutter=shutter;
        ui.postDelayed(timeout,240);
        settle();
    }

    private void settle() {
        if (!zoomPending && !zoomPosted && !evPosted && !evPending) releaseShutter();
    }

    private void releaseShutter() {
        ui.removeCallbacks(timeout);
        Runnable next=waitingShutter;
        waitingShutter=null;
        if (next!=null) next.run();
    }

    private void focus(float x,float y) {
        if (camera==null) return;
        int request=++focusId;
        CameraInfo info=camera.getCameraInfo();
        MeteringPoint point=ui.preview.getMeteringPointFactory().createPoint(x,y);
        FocusMeteringAction action=new FocusMeteringAction.Builder(point)
                .setAutoCancelDuration(3,TimeUnit.SECONDS).build();
        boolean meters=info.isFocusMeteringSupported(action);
        boolean adjustable=evStep>0 && evHigh>evLow;
        if (!meters && !adjustable) return;
        int bottom=ui.zoomScroll.getVisibility()==VISIBLE ? ui.stage.getHeight()-ui.zoomScroll.getTop() : 0;
        if (ui.currentZoom.getVisibility()==VISIBLE) bottom+=ui.dp(30);
        if (ui.tray.getVisibility()==VISIBLE) bottom=Math.max(bottom,ui.stage.getBottom()-ui.tray.getTop());
        ui.meter.show(x,y,adjustable,bottom,ui.overImage ? ui.dp(52) : 0);
        if (adjustable) exposure(0,false);
        if (!meters) return;
        boolean hasAF=info.isFocusMeteringSupported(new FocusMeteringAction.Builder(point,
                FocusMeteringAction.FLAG_AF).build());
        ListenableFuture<FocusMeteringResult> result=camera.getCameraControl().startFocusAndMetering(action);
        result.addListener(() -> {
            if (request!=focusId) return;
            try {
                FocusMeteringResult state=result.get();
                if (hasAF) ui.meter.result(state.isFocusSuccessful());
            } catch (Exception e) { ui.meter.result(false); }
        },ui::post);
    }
}
