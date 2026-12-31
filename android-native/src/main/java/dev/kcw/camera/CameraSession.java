package dev.kcw.camera;

import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CaptureRequest;
import android.os.Build;
import android.util.Size;
import android.util.SizeF;
import androidx.annotation.OptIn;
import androidx.camera.camera2.interop.*;
import androidx.camera.core.*;
import androidx.camera.core.resolutionselector.*;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.video.*;
import androidx.camera.view.PreviewView;
import androidx.lifecycle.LifecycleOwner;
import java.util.*;
import static androidx.camera.core.ImageCapture.*;

@OptIn(markerClass = ExperimentalCamera2Interop.class)
final class CameraSession {
    record Lens(CameraInfo info, String id, String physical, float factor, String description) {
        String key() { return id+"/"+physical; }
        String title() {
            if (factor <= 0) return "추가 렌즈";
            if (physical == null && factor == 1) return "기본";
            String type = factor < .82f ? "초광각" : factor > 1.45f ? "망원" : "광각";
            return type + String.format(Locale.US,"  ≈%.1f×",factor);
        }
    }

    // A physical CameraInfo in CameraX 1.6.2 throws on getIntrinsicZoomRatio().
    // Use static metadata as an estimate, never as an optical switching promise.
    static float equivalent(float mm, float sensorWidth) {
        return mm > 0 && sensorWidth > 0 ? mm * 36 / sensorWidth : 0;
    }

    private static float equivalent(Camera2CameraInfo metadata) {
        SizeF sensor = metadata.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE);
        float[] mm = metadata.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS);
        return sensor == null || mm == null || mm.length == 0 ? 0 : equivalent(mm[0],sensor.getWidth());
    }

    static boolean childOf(CameraInfo parent,String id) {
        if (Build.VERSION.SDK_INT>=29) for (CameraInfo sensor:parent.getPhysicalCameraInfos())
            if (id.equals(Camera2CameraInfo.from(sensor).getCameraId())) return true;
        return false;
    }

    static List<Lens> cameras(ProcessCameraProvider provider, int facing) {
        List<Lens> list = new ArrayList<>();

        float primaryMm=0;
        for (CameraInfo info : provider.getAvailableCameraInfos()) {
            if (info.getLensFacing() != facing) continue;
            Camera2CameraInfo metadata = Camera2CameraInfo.from(info);
            String id = metadata.getCameraId();
            float eq = equivalent(metadata);
            if (list.isEmpty()) primaryMm=eq;
            float factor=1;
            if (!list.isEmpty()) {
                try { factor=info.getIntrinsicZoomRatio(); }
                catch (UnsupportedOperationException ignored) { factor=0; }
                if (factor<=0 && primaryMm>0) factor=eq/primaryMm;
            }
            list.add(new Lens(info,id,null,factor,"카메라 " + id + focal(eq)));
        }
        if (Build.VERSION.SDK_INT >= 29) {
            Set<String> seen = new HashSet<>();
            for (Lens lens : list) seen.add(lens.id);
            for (Lens parent : new ArrayList<>(list)) {
                List<Lens> children = new ArrayList<>();
                for (CameraInfo physical : parent.info.getPhysicalCameraInfos()) {
                    Camera2CameraInfo sensor = Camera2CameraInfo.from(physical);
                    String inner = sensor.getCameraId();
                    if (!seen.add(inner)) continue;
                    float eq = equivalent(sensor);
                    children.add(new Lens(parent.info,parent.id,inner,primaryMm>0 ? eq/primaryMm : 0,
                            "센서 " + parent.id + "/" + inner + focal(eq)));
                }
                children.sort(Comparator.comparing(Lens::physical));
                list.addAll(children);
            }
        }
        return list;
    }

    private static String focal(float eq) {
        return eq > 0 ? String.format(Locale.US,"   환산 약 %.0f mm",eq) : "";
    }

    static List<Integer> modes(boolean flash, int[] aeModes) {
        List<Integer> modes = new ArrayList<>();
        modes.add(FLASH_MODE_OFF);
        if (flash && aeModes != null) {
            for (int mode : aeModes) {
                if (mode == CaptureRequest.CONTROL_AE_MODE_ON_AUTO_FLASH) modes.add(FLASH_MODE_AUTO);
            }
            // CameraX can also implement ON using a torch for the duration of the shot.
            modes.add(FLASH_MODE_ON);
        }
        return modes;
    }

    static List<Float> stops(float min, float max) {
        List<Float> stops = new ArrayList<>();
        if (max <= min) return stops;
        if (min < 1) stops.add(min);
        for (float x : new float[]{1,2,3,5}) if (x >= min && x <= max) stops.add(x);
        if (!stops.contains(min)) stops.add(0,min);
        if (stops.size() < 2 && !stops.contains(max)) stops.add(max);
        // If a real endpoint such as 0.99 rounds to 1, keep the exact 1x button.
        Set<String> labels = new HashSet<>();
        for (int i=stops.size()-1;i>=0;i--)
            if (!labels.add(CameraControls.format(stops.get(i)))) stops.remove(i);
        return stops;
    }

    final CaptureFacts facts = new CaptureFacts();
    final Camera camera;
    final ImageCapture photo;
    final VideoCapture<Recorder> video;
    final List<Integer> flashes;
    final Lens lens;

    CameraSession(LifecycleOwner owner, ProcessCameraProvider provider, PreviewView view,
                  Lens lens, boolean movie, boolean wide, boolean high, FrameEffect effect,
                  int preferredFlash) {
        this.lens = lens;
        CameraInfo info = lens.info;
        int[] modes = Camera2CameraInfo.from(info).getCameraCharacteristic(
                CameraCharacteristics.CONTROL_AE_AVAILABLE_MODES);
        flashes = modes(!movie && lens.physical == null && info.hasFlashUnit(),modes);
        int flash = flashes.contains(preferredFlash) ? preferredFlash : FLASH_MODE_OFF;

        Preview.Builder previewBuilder = new Preview.Builder();
        new Camera2Interop.Extender<>(previewBuilder).setSessionCaptureCallback(facts);
        UseCaseGroup.Builder group = new UseCaseGroup.Builder().setViewPort(
                Objects.requireNonNull(view.getViewPort()));
        if (effect != null) group.addEffect(effect.effect());
        if (movie) {
            QualitySelector selector = QualitySelector.fromOrderedList(
                    Arrays.asList(Quality.FHD,Quality.HD,Quality.SD),FallbackStrategy.higherQualityOrLowerThan(Quality.SD));
            Recorder recorder = new Recorder.Builder().setQualitySelector(selector).build();
            video = new VideoCapture.Builder<>(recorder)
                    .setMirrorMode(MirrorMode.MIRROR_MODE_ON_FRONT_ONLY).build();
            photo = null;
            group.addUseCase(video);
        } else {
            ResolutionSelector.Builder resolution = new ResolutionSelector.Builder()
                    .setAspectRatioStrategy(wide ? AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY
                            : AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                    .setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY);
            if (high) resolution.setAllowedResolutionMode(ResolutionSelector.PREFER_HIGHER_RESOLUTION_OVER_CAPTURE_RATE);
            ImageCapture.Builder capture = new ImageCapture.Builder()
                    .setResolutionSelector(resolution.build()).setFlashMode(flash)
                    .setCaptureMode(high ? CAPTURE_MODE_MAXIMIZE_QUALITY : CAPTURE_MODE_MINIMIZE_LATENCY)
                    .setJpegQuality(97);
            if (Build.VERSION.SDK_INT >= 29 && lens.physical != null) {
                new Camera2Interop.Extender<>(previewBuilder).setPhysicalCameraId(lens.physical);
                new Camera2Interop.Extender<>(capture).setPhysicalCameraId(lens.physical);
            }
            photo = capture.build();
            video = null;
            group.addUseCase(photo);
        }
        Preview preview = previewBuilder.build();
        preview.setSurfaceProvider(view.getSurfaceProvider());
        group.addUseCase(preview);
        camera = provider.bindToLifecycle(owner,info.getCameraSelector(),group.build());
    }

    String resolution() {
        ResolutionInfo info = photo != null ? photo.getResolutionInfo() : video.getResolutionInfo();
        if (info == null) return "확인 중";
        Size size = info.getResolution();
        return size.getWidth() + " × " + size.getHeight() + "  →  " +
                info.getCropRect().width() + " × " + info.getCropRect().height();
    }
}
