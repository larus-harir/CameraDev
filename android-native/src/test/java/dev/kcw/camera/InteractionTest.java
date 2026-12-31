package dev.kcw.camera;

import android.app.Activity;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Range;
import android.util.Rational;
import android.view.*;
import androidx.camera.core.*;
import androidx.lifecycle.MutableLiveData;
import com.google.common.util.concurrent.ListenableFuture;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import java.lang.reflect.Proxy;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.BiFunction;
import static android.view.MotionEvent.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="ko-rKR-w400dp-h840dp-mdpi")
public class InteractionTest {
    // Observe actual CameraControl calls while dispatching Android pointer sequences.
    // No optics or timing measurements are inferred from this double.
    private static <T> T stub(Class<T> type,BiFunction<String,Object[],Object> commands) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(),new Class<?>[]{type},
                (o,m,args) -> commands.apply(m.getName(),args)));
    }

    static final class Pending<T> extends FutureTask<T> implements ListenableFuture<T> {
        Runnable callback;
        Pending(T value) { super(() -> value); }
        @Override public void addListener(Runnable r,Executor e) { callback=() -> e.execute(r); }
        @Override public void done() { callback.run(); }
    }

    static class Rig {
        int focus,ev;
        float zoom=1;
        final List<Pending<?>> requests=new ArrayList<>();
        final CameraControls controls;
        private Pending<?> pending(Object result) {
            Pending<?> future=new Pending<>(result);
            requests.add(future);
            return future;
        }
        Rig(Finder ui) {
            CameraControl control=stub(CameraControl.class,(name,a) -> switch(name) {
                case "startFocusAndMetering" -> {
                    focus++;
                    yield pending(FocusMeteringResult.create(true));
                }
                case "setZoomRatio" -> {
                    zoom=(float)a[0];
                    yield pending(null);
                }
                case "setExposureCompensationIndex" -> {
                    ev=(int)a[0];
                    yield pending(ev);
                }
                default -> throw new AssertionError(name);
            });
            ExposureState exposure=stub(ExposureState.class,(name,a) -> switch(name) {
                case "isExposureCompensationSupported" -> true;
                case "getExposureCompensationIndex" -> ev;
                case "getExposureCompensationRange" -> new Range<>(-6,6);
                case "getExposureCompensationStep" -> new Rational(1,3);
                default -> throw new AssertionError(name);
            });
            ZoomState state=stub(ZoomState.class,(name,a) -> switch(name) {
                case "getZoomRatio" -> zoom;
                case "getMinZoomRatio" -> .57f;
                case "getMaxZoomRatio" -> 8f;
                default -> throw new AssertionError(name);
            });
            CameraInfo info=stub(CameraInfo.class,(name,a) -> switch(name) {
                case "getExposureState" -> exposure;
                case "isFocusMeteringSupported" -> true;
                case "getZoomState" -> new MutableLiveData<>(state);
                default -> throw new AssertionError(name);
            });
            Camera camera=stub(Camera.class,(name,a) -> switch(name) {
                case "getCameraControl" -> control;
                case "getCameraInfo" -> info;
                default -> throw new AssertionError(name);
            });
            controls=new CameraControls(ui);
            ZoomTrack track=new ZoomTrack(.57f,8);
            controls.bind(camera,1,track,track.base,(i,v) -> false,1);
        }
    }

    static void event(View view,int action,float... coords) {
        long t=SystemClock.uptimeMillis();
        int n=coords.length/2;
        PointerCoords[] points=new PointerCoords[n];
        PointerProperties[] props=new PointerProperties[n];
        for(int i=0;i<n;i++) {
            points[i]=new PointerCoords();
            points[i].x=coords[2*i];
            points[i].y=coords[2*i+1];
            props[i]=new PointerProperties();
            props[i].id=i;
            props[i].toolType=TOOL_TYPE_FINGER;
        }
        MotionEvent e=MotionEvent.obtain(t,t,action,n,props,points,0,0,1,1,0,0,InputDevice.SOURCE_TOUCHSCREEN,0);
        view.dispatchTouchEvent(e);
        e.recycle();
    }
    static void settle() { Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(34)); }

    @Test public void tapDragPinchAndShutterUseTheSameCamera() {
        try (var controller=Robolectric.buildActivity(Activity.class).setup()) {
            Finder ui=new Finder(controller.get());
            controller.get().setContentView(ui);
            ui.status.setVisibility(View.GONE);
            settle();
            Rig rig=new Rig(ui);
            settle();
            View preview=ui.preview;
            event(preview,ACTION_DOWN,150,240);
            event(preview,ACTION_UP,150,240);
            assertEquals(1,rig.focus);
            event(preview,ACTION_DOWN,198,240);
            event(preview,ACTION_MOVE,198,182);
            event(preview,ACTION_UP,198,182);
            settle();
            assertEquals(3,rig.ev);
            assertEquals(1,rig.focus);
            View button=ui.zoom.findViewWithTag(2f);
            button.performClick();
            settle();
            assertEquals(2,rig.zoom,0);
            event(preview,ACTION_DOWN,150,180);
            event(preview,ACTION_POINTER_DOWN|(1<<ACTION_POINTER_INDEX_SHIFT),150,180,250,180);
            event(preview,ACTION_MOVE,125,180,275,180);
            event(preview,ACTION_POINTER_UP|(1<<ACTION_POINTER_INDEX_SHIFT),125,180,275,180);
            event(preview,ACTION_UP,125,180);
            settle();
            assertEquals(3,rig.zoom,.001f);
            assertEquals(1,rig.focus);
            event(button,ACTION_DOWN,14,15);
            event(button,ACTION_MOVE,-98,15);
            event(button,ACTION_UP,-98,15);
            int[] fired={0};
            rig.controls.afterControls(() -> fired[0]++);
            assertEquals(1.5f,rig.zoom,.001f);
            assertEquals(0,fired[0]);
            // Last zoom completes first. Older requests may finish out of order.
            Collections.reverse(rig.requests);
            for (Pending<?> p:rig.requests) p.run();
            settle();
            assertEquals(1,fired[0]);
            assertEquals(View.VISIBLE,ui.currentZoom.getVisibility());
            int count=rig.requests.size();
            ui.currentZoom.performClick();
            settle();
            assertEquals(View.VISIBLE,ui.ruler.getVisibility());
            assertEquals(count,rig.requests.size());
            event(preview,ACTION_DOWN,20,20);
            event(preview,ACTION_UP,20,20);
            settle();
            assertEquals(0,rig.ev);
            assertEquals(2,rig.focus);
            rig.controls.afterControls(() -> fired[0]++);
            rig.controls.detach();
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));
            assertEquals(1,fired[0]);
        }
    }
}
