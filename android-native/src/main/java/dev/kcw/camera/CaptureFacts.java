package dev.kcw.camera;

import android.hardware.camera2.*;
import android.os.Build;
import android.os.SystemClock;
import java.util.Locale;

/** Read-only HAL reports. An absent key is not evidence of a specific lens or flash behavior. */
final class CaptureFacts extends CameraCaptureSession.CaptureCallback {
    private volatile String live = "확인 중";
    private volatile String last = "아직 정보 없음";
    private long next;

    @Override public void onCaptureCompleted(CameraCaptureSession session, CaptureRequest request,
                                             TotalCaptureResult result) {
        boolean photo = Integer.valueOf(CaptureRequest.CONTROL_CAPTURE_INTENT_STILL_CAPTURE)
                .equals(request.get(CaptureRequest.CONTROL_CAPTURE_INTENT));
        long now = SystemClock.elapsedRealtime();
        if (!photo && now < next) return;
        next = now + 800;
        String sensor = Build.VERSION.SDK_INT >= 29 ?
                result.get(CaptureResult.LOGICAL_MULTI_CAMERA_ACTIVE_PHYSICAL_ID) : null;
        Float focal = result.get(CaptureResult.LENS_FOCAL_LENGTH);
        String mm = focal == null ? "초점거리 미보고" : String.format(Locale.US,"%.1f mm",focal);
        live = (sensor == null ? "센서 ID 미보고" : "활성 센서 " + sensor) + "  ·  " + mm;
        Float ratio = Build.VERSION.SDK_INT >= 30 ? result.get(CaptureResult.CONTROL_ZOOM_RATIO) : null;
        android.graphics.Rect crop = result.get(CaptureResult.SCALER_CROP_REGION);
        if (ratio != null) live += "  ·  "+CameraControls.diagnostic(ratio)+"×";
        if (crop != null) live += "\n센서 영역 "+crop.toShortString();
        if (!photo) return;
        Integer flash = result.get(CaptureResult.FLASH_STATE);
        String report = flash == null ? "미보고" : switch (flash) {
            case CaptureResult.FLASH_STATE_FIRED -> "발광";
            case CaptureResult.FLASH_STATE_PARTIAL -> "부분 발광";
            case CaptureResult.FLASH_STATE_READY -> "대기";
            case CaptureResult.FLASH_STATE_CHARGING -> "충전 중";
            default -> "사용 불가";
        };
        last = "플래시 " + report + "  ·  " + mm;
    }

    String describe() { return live + "\n이번 연결의 마지막 사진\n" + last; }
}
