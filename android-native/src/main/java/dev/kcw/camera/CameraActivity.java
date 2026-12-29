package dev.kcw.camera;

import android.annotation.SuppressLint;
import android.app.AlertDialog;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import androidx.activity.ComponentActivity;
import androidx.activity.OnBackPressedCallback;
import androidx.camera.core.*;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.video.*;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import androidx.core.view.*;
import com.google.common.util.concurrent.ListenableFuture;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import static android.Manifest.permission.*;
import static android.view.View.*;
import static androidx.camera.core.CameraSelector.*;
import static androidx.camera.core.ImageCapture.*;
import static dev.kcw.camera.Finder.*;

public final class CameraActivity extends ComponentActivity {
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static final String[] RATIOS = {"3:4","9:16","1:1"};
    private static final float[] ASPECTS = {4f/3,16f/9,1};
    private Finder ui;
    private CameraControls controls;
    private SharedPreferences prefs;
    private Executor main;
    private ProcessCameraProvider provider;
    private CameraSession session;
    private FrameEffect effect;
    private Recording recording;
    private boolean resumed, opening, ready, taking, movie, high, audio, original, noEffect;
    private boolean requested, countdown, stopping, rebind;
    private int facing = LENS_FACING_BACK, lensIndex, ratio, timer, strength, pending, generation;
    private boolean film, frame, reviewing, torch, processingVideo, opened;
    private static boolean checkedStaging;
    private int videoRatio = 1, frameNumber;
    private Look look;
    private Uri last;
    private final Runnable bindTask = this::bind;
    private final Runnable tick = this::timerTick;
    private int seconds;
    private int deviceDegrees = -1;
    private OrientationEventListener orientation;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        WindowCompat.setDecorFitsSystemWindows(getWindow(),false);
        main = ContextCompat.getMainExecutor(this);
        // A process can be killed between JPEG creation and publication. Never
        // auto-publish an orphan, especially when the user requires confirmation.
        if (!checkedStaging) {
            checkedStaging = true;
            File[] interrupted = getFilesDir().listFiles((dir,name) ->
                    (name.startsWith("IMG_") && name.endsWith(".jpg")) ||
                    (name.startsWith("VID_") && name.endsWith(".mp4")));
            if (interrupted!=null) for (File file : interrupted)
                if (file.length()>0) retain(file);
        }
        prefs = getSharedPreferences("camera",MODE_PRIVATE);
        SharedPreferences old = getSharedPreferences("FlutterSharedPreferences",MODE_PRIVATE);
        high = prefs.getBoolean("high",false);
        original = prefs.getBoolean("original",old.getBoolean("flutter.saveOriginalAlongsideFilter",false));
        frameNumber = prefs.getInt("number",1);
        film = prefs.getBoolean("film",false);
        readStyle();
        ratio = prefs.getInt("ratio",0);
        audio = granted(RECORD_AUDIO) && prefs.getBoolean("audio",false);
        orientation = new OrientationEventListener(this) {
            @Override public void onOrientationChanged(int degrees) {
                if (degrees != ORIENTATION_UNKNOWN) deviceDegrees = degrees;
            }
        };
        ui = new Finder(this);
        ui.overlay.grid = prefs.getBoolean("grid",old.getBoolean("flutter.showGrid",false));
        ui.onGeometry = this::schedule;
        ViewCompat.setOnApplyWindowInsetsListener(ui,(v,insets) -> {
            androidx.core.graphics.Insets safe = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            v.setPadding(safe.left,safe.top,safe.right,safe.bottom);
            return insets;
        });
        setContentView(ui);
        controls = new CameraControls(ui);
        ui.preview.getPreviewStreamState().observe(this,stream -> {
            if (opened && stream==PreviewView.StreamState.STREAMING) activate();
        });
        ui.shutter.setOnClickListener(v -> shutter());
        ui.flash.setOnClickListener(v -> flash());
        ui.flip.setOnClickListener(v -> {
            if (!free()) return;
            facing = opposite();
            lensIndex = 0;
            schedule();
        });
        ui.ratio.setOnClickListener(v -> {
            if (!free()) return;
            if (movie) videoRatio = (videoRatio+1)%RATIOS.length;
            else ratio = (ratio+1)%RATIOS.length;
            prefs.edit().putInt("ratio",ratio).apply();
            layoutMode();
        });
        ui.digital.setOnClickListener(v -> switchStyle(false));
        ui.film.setOnClickListener(v -> switchStyle(true));
        ui.frame.setOnClickListener(v -> {
            if (!free()) return;
            frame = !frame;
            applyColor();
        });
        ui.photo.setOnClickListener(v -> mode(false));
        ui.movie.setOnClickListener(v -> mode(true));
        ui.more.setOnClickListener(v -> { if (free()) settings(); });
        ui.recent.setOnClickListener(v -> openRecent());
        ui.filter.setOnClickListener(v -> {
            if (free()) panel(ui.tray.getVisibility() != VISIBLE);
        });
        ui.samples(chosen -> {
            if (!free()) return;
            look = chosen;
            if (chosen==Look.CLEAN && !movie) frame = false;
            applyColor();
        });
        ui.strength.setContentDescription("필터 강도");
        ui.strength.setOnSeekBarChangeListener(new CameraControls.Slider() {
            @Override void changed(int value) { strength = value; applyColor(); }
        });
        getOnBackPressedDispatcher().addCallback(this,new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() {
                if (countdown) cancelTimer();
                else if (recording != null) stopVideo();
                else if (ui.tray.getVisibility() == VISIBLE) panel(false);
                else finish();
            }
        });
        layoutMode();
        applyColor();
        status("카메라 준비 중",null);
        if (!allowed()) permission();
    }

    private boolean granted(String name) {
        return checkSelfPermission(name) == PackageManager.PERMISSION_GRANTED;
    }

    private boolean allowed() {
        return granted(CAMERA) && (Build.VERSION.SDK_INT >= 29 || granted(WRITE_EXTERNAL_STORAGE));
    }

    private void permission() {
        if (requested) return;
        requested = true;
        requestPermissions(Build.VERSION.SDK_INT >= 29 ? new String[]{CAMERA}
                : new String[]{CAMERA,WRITE_EXTERNAL_STORAGE},1);
    }

    @Override public void onRequestPermissionsResult(int code,String[] names,int[] results) {
        super.onRequestPermissionsResult(code,names,results);
        requested = false;
        if (code == 2) {
            audio = granted(RECORD_AUDIO);
            prefs.edit().putBoolean("audio",audio).apply();
            if (!audio) message("마이크 권한이 없어 무음으로 녹화합니다");
            showFlash();
        }
        if (resumed) schedule();
    }

    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        deviceDegrees = -1;
        if (orientation.canDetectOrientation()) orientation.enable();
        audio = granted(RECORD_AUDIO) && prefs.getBoolean("audio",false);
        schedule();
        String uri = prefs.getString("recent",null);
        if (uri != null) thumbnail(Uri.parse(uri));
    }

    @Override protected void onPause() {
        resumed = false;
        orientation.disable();
        cancelTimer();
        stopVideo();
        if (torch && session != null) session.camera.getCameraControl().enableTorch(false);
        torch = false;
        super.onPause();
    }

    @Override protected void onStop() {
        disconnect();
        super.onStop();
    }

    private void disconnect() {
        generation++;
        opened = false;
        torch = false;
        ready = false;
        controls.bind(null);
        if (session != null) {
            CameraInfo info = session.camera.getCameraInfo();
            info.getCameraState().removeObservers(this);
            info.getZoomState().removeObservers(this);
            session = null;
        }
        if (provider != null) provider.unbindAll();
        if (effect != null) effect.release();
        effect = null;
    }

    private void schedule() {
        if (!resumed) return;
        ready = false;
        ui.removeCallbacks(bindTask);
        ui.post(bindTask);
    }

    private void bind() {
        if (!resumed || requested || isDestroyed()) return;
        if (taking || recording != null) { rebind = true; return; }
        rebind = false;
        cancelTimer();
        if (!allowed()) {
            disconnect();
            panel(false);
            status("촬영 권한이 필요합니다\n눌러서 권한 설정",v -> {
                if (shouldShowRequestPermissionRationale(CAMERA) ||
                        (Build.VERSION.SDK_INT < 29 && shouldShowRequestPermissionRationale(WRITE_EXTERNAL_STORAGE))) permission();
                else startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));
            });
            return;
        }
        if (provider == null) {
            if (opening) return;
            opening = true;
            ListenableFuture<ProcessCameraProvider> future = ProcessCameraProvider.getInstance(this);
            future.addListener(() -> {
                opening = false;
                try { provider = future.get(); schedule(); }
                catch (Exception error) { problem(); }
            },main);
            return;
        }
        if (ui.preview.getViewPort() == null) return;
        disconnect();
        status("카메라 준비 중",null);
        int token = generation;
        try {
            List<CameraSession.Lens> list = lenses();
            if (list.isEmpty()) {
                facing = opposite();
                list = lenses();
            }
            if (list.isEmpty()) { problem(); return; }
            if (lensIndex >= list.size()) lensIndex = 0;
            CameraSession.Lens lens = list.get(lensIndex);
            // Still preview goes straight to the TextureView. Video needs a shared
            // processor because the encoder cannot see the display's layer paint.
            if (movie && !original && !noEffect) {
                effect = new FrameEffect(() -> main.execute(() -> {
                    if (token == generation) fallback(true);
                }));
                effect.setColor(look.matrix(strength));
            }
            applyColor();
            session = new CameraSession(this,provider,ui.preview,lens,movie,(movie ? videoRatio : ratio)==1,high,effect,
                    prefs.getInt("flash",prefs.getInt("flash."+lens.id(),FLASH_MODE_OFF)));
            applyRotation();
            showFlash();
            ui.flip.setVisibility(CameraSession.cameras(provider,opposite()).isEmpty() ? INVISIBLE : VISIBLE);
            ui.filter.setVisibility(noEffect ? INVISIBLE : VISIBLE);
            List<CameraSession.Lens> choices = list;
            controls.lensChooser = choices.size()>1 ? () -> chooseLens(choices) : null;
            controls.bind(session);
            CameraInfo info = session.camera.getCameraInfo();
            info.getZoomState().observe(this,controls::showZoom);
            info.getCameraState().observe(this,state -> {
                if (generation != token) return;
                if (state.getType()!=CameraState.Type.OPEN || state.getError()!=null) opened=false;
                if (state.getError() != null) {
                    ready = false;
                    update();
                    ui.postDelayed(() -> {
                        CameraState current = info.getCameraState().getValue();
                        if (generation == token && current != null && current.getError() != null) fallback(false);
                    },1000);
                } else if (state.getType() == CameraState.Type.OPEN) {
                    if (info.hasFlashUnit()) {
                        ListenableFuture<Void> off = session.camera.getCameraControl().enableTorch(false);
                        off.addListener(() -> {
                            if (generation != token) return;
                            try { off.get(); activate(); }
                            catch (Exception error) { problem(); }
                        },main);
                    } else activate();
                } else {
                    ready = false;
                    update();
                }
            });
            ui.postDelayed(() -> {
                if (token == generation && resumed && (!ready || ui.preview.getPreviewStreamState().getValue()
                        != PreviewView.StreamState.STREAMING)) fallback(false);
            },12000);
        } catch (RuntimeException error) {
            fallback(false);
        }
    }

    private void activate() {
        opened = true;
        if (ui.preview.getPreviewStreamState().getValue()!=PreviewView.StreamState.STREAMING) return;
        ready = true;
        status(null,null);
    }

    private void problem() {
        disconnect();
        status("카메라를 열 수 없습니다\n눌러서 다시 시도",v -> schedule());
    }

    private void fallback(boolean rendering) {
        if (!resumed) return;
        if (recording != null) stopVideo();
        if (lensIndex != 0) {
            lensIndex = 0;
            message("선택한 센서에 연결할 수 없어 기본 카메라로 돌아갑니다");
        } else if (high && !movie && !rendering) {
            high = false;
            message("고해상도 연결 실패 · 이번 세션은 일반 촬영으로 전환합니다");
        } else if (movie && effect != null && !noEffect) {
            noEffect = true;
            panel(false);
            ui.showLook(Look.CLEAN,0);
            message("필터 연결 실패 · 이번 세션은 원본으로 촬영합니다");
        } else if (movie) {
            movie = false;
            noEffect = false;
            layoutMode();
            message("동영상을 사용할 수 없어 사진으로 돌아갑니다");
        } else { problem(); return; }
        schedule();
    }

    private int opposite() { return facing == LENS_FACING_BACK ? LENS_FACING_FRONT : LENS_FACING_BACK; }
    private boolean free() { return !reviewing && ready && resumed && !taking && !countdown && recording == null; }

    private void status(String text, OnClickListener action) {
        ui.status.setText(text);
        ui.status.setOnClickListener(action);
        ui.status.setVisibility(text == null ? GONE : VISIBLE);
        update();
    }

    private void update() {
        boolean active = free();
        for (View v : new View[]{ui.ratio,ui.more,ui.flip,ui.flash,ui.filter,ui.photo,ui.movie,ui.recent,ui.digital,ui.film,ui.frame,ui.strength}) {
            v.setEnabled(active);
            v.setAlpha(active ? 1f : .38f);
        }
        ui.strength.setEnabled(active && look!=Look.CLEAN);
        ui.digital.setEnabled(active && !noEffect);
        ui.film.setEnabled(active && !noEffect);
        ui.recent.setEnabled(!taking && !reviewing && !countdown && recording==null);
        boolean canShoot = (active && pending < 3 && !(movie && processingVideo)) || countdown || (recording != null && !stopping);
        ui.shutter.setEnabled(canShoot);
        ui.shutter.setAlpha(canShoot ? 1f : .45f);
        ui.setMode(movie,recording != null);
        if (countdown) ui.shutter.setContentDescription("타이머 취소");
        ui.recent.setAlpha(pending > 0 ? .55f : 1f);
    }

    private void mode(boolean video) {
        if (!free() || movie == video) return;
        movie = video;
        noEffect = false;
        lensIndex = 0;
        layoutMode();
    }

    private void layoutMode() {
        panel(false);
        ui.ratio.setText(RATIOS[movie ? videoRatio : ratio]);
        ui.ratio.setContentDescription("화면 비율 " + ui.ratio.getText());
        ui.aspect(ASPECTS[movie ? videoRatio : ratio]);
        ui.setMode(movie,false);
        schedule();
    }

    private void panel(boolean open) {
        ui.tray.setVisibility(open ? VISIBLE : GONE);
        ui.zoomScroll.setVisibility(open || ui.zoom.getChildCount()==0 ? GONE : VISIBLE);
        ui.showLook(look,strength);
        ui.ruler.setVisibility(GONE);
        if (open) ui.sampleScroll.post(() -> {
            View selected = ui.samples.findViewWithTag(look);
            if (selected != null) ui.sampleScroll.smoothScrollTo(
                    selected.getLeft() + (selected.getWidth()-ui.sampleScroll.getWidth())/2,0);
        });
    }

    private List<CameraSession.Lens> lenses() {
        List<CameraSession.Lens> list = CameraSession.cameras(provider,facing);
        if (movie) list.removeIf(l -> l.physical()!=null);
        return list;
    }

    private void chooseLens(List<CameraSession.Lens> list) {
        if (!free()) return;
        String[] names = new String[list.size()];
        for (int i=0; i<names.length; i++) names[i] = i==0 ? "기본 카메라" : list.get(i).title();
        new AlertDialog.Builder(this).setTitle("렌즈").setSingleChoiceItems(names,lensIndex,(d,i) -> {
            d.dismiss();
            if (i==lensIndex || !free()) return;
            lensIndex = i;
            schedule();
        }).show();
    }

    private void readStyle() {
        Look fallback = film ? Look.LIGHTROOM : Look.CRISP;
        try { look = Look.valueOf(prefs.getString("look."+film,fallback.name())); }
        catch (IllegalArgumentException invalid) { look = fallback; }
        strength = prefs.getInt("strength."+film,100);
        frame = prefs.getBoolean("frame."+film,false);
    }

    private void switchStyle(boolean next) {
        if (!free() || noEffect) return;
        if (film==next) { panel(ui.tray.getVisibility()!=VISIBLE); return; }
        film = next;
        readStyle();
        applyColor();
        panel(true);
    }

    private Recipe snapshot() {
        return new Recipe(look,strength,film,frame && !movie,System.currentTimeMillis(),frameNumber);
    }

    private void applyColor() {
        ui.filmMode = film;
        ui.showLook(look,strength);
        ui.frame.setVisibility(movie ? GONE : VISIBLE);
        ui.frame.setSelected(frame);
        ui.frame.setTextColor(frame ? GOLD : WHITE);
        ui.frame.setBackground(frame ? ui.round(0x4affb552,7) : null);
        ui.overlay.recipe = movie ? null : snapshot();
        FrameLayout.LayoutParams zoomBox = (FrameLayout.LayoutParams)ui.zoomScroll.getLayoutParams();
        int bottom = ui.dp(!movie && frame ? (film ? 24 : 40) : 12);
        if (zoomBox.bottomMargin!=bottom) {
            zoomBox.bottomMargin = bottom;
            ui.zoomScroll.requestLayout();
            ((FrameLayout.LayoutParams)ui.ruler.getLayoutParams()).bottomMargin = bottom+ui.dp(54);
        }
        ui.overlay.invalidate();
        ui.shutter.invalidate();
        prefs.edit().putBoolean("film",film).putString("look."+film,look.name())
                .putInt("strength."+film,strength).putBoolean("frame."+film,frame).apply();
        float[] matrix = noEffect ? null : look.matrix(strength);
        if (effect != null) effect.setColor(matrix);
        ui.previewColor(effect == null ? matrix : null);
    }

    private void flash() {
        if (!free()) return;
        if (movie) {
            if (!audio && !granted(RECORD_AUDIO)) {
                requested = true;
                requestPermissions(new String[]{RECORD_AUDIO},2);
            } else {
                audio = !audio;
                prefs.edit().putBoolean("audio",audio).apply();
                showFlash();
            }
            return;
        }
        List<Integer> modes = session.flashes;
        int index = modes.indexOf(session.photo.getFlashMode());
        int next = modes.get((index+1)%modes.size());
        session.photo.setFlashMode(next);
        prefs.edit().putInt("flash",next).putInt("flash."+session.lens.id(),next).apply();
        showFlash();
    }

    private void showFlash() {
        if (session == null) return;
        ui.flash.setVisibility(movie || session.flashes.size()>1 ? VISIBLE : INVISIBLE);
        if (movie) {
            ui.flash.setText(audio ? "녹음" : "무음");
            ui.icon(ui.flash,audio ? MIC : MIC+"M3 3L21 21",audio ? "마이크 켜짐" : "마이크 꺼짐",audio ? GOLD : WHITE);
        } else {
            int mode = session.photo.getFlashMode();
            ui.flash.setText(mode == FLASH_MODE_AUTO ? "AUTO" : mode==FLASH_MODE_ON ? "ON" : "OFF");
            ui.icon(ui.flash,mode == FLASH_MODE_OFF ? OFF : FLASH,"플래시 " + ui.flash.getText(),
                    mode==FLASH_MODE_OFF ? WHITE : GOLD);
        }
    }

    private void settings() {
        List<String> items = new ArrayList<>();
        items.add("격자선    " + (ui.overlay.grid ? "켬" : "끔"));
        items.add("타이머    " + (timer==0 ? "끔" : timer+"초"));
        items.add("필터 사용 시 원본도 저장    " + (original ? "켬" : "끔"));
        if (!movie) {
            items.add("해상도 우선    " + (high ? "켬" : "끔"));
            items.add("촬영 후 미리보기    " + (prefs.getBoolean("review",false) ? "켬" : "끔"));
            items.add("저장 전 확인    " + (prefs.getBoolean("ask",false) ? "켬" : "끔"));
        } else if (session.camera.getCameraInfo().hasFlashUnit()) {
            items.add("동영상 조명    " + (torch ? "켬" : "끔"));
        }
        File[] retry = getFilesDir().listFiles((dir,name) -> name.startsWith("retry_"));
        int retryIndex = items.size();
        if (retry != null && retry.length>0 && pending==0) items.add("저장 재시도    "+retry.length+"개");
        new AlertDialog.Builder(this).setTitle("촬영 설정").setItems(items.toArray(new String[0]),(dialog,index) -> {
            if (!free()) return;
            if (index == retryIndex) {
                for (File file : retry) save(file,null,false);
                return;
            }
            switch (index) {
                case 0 -> {
                    ui.overlay.grid = !ui.overlay.grid;
                    ui.overlay.invalidate();
                    prefs.edit().putBoolean("grid",ui.overlay.grid).apply();
                }
                case 1 -> new AlertDialog.Builder(this).setTitle("타이머").setItems(
                        new String[]{"끔","3초","5초","10초"},(d,i) -> timer = new int[]{0,3,5,10}[i]).show();
                case 2 -> {
                    original = !original;
                    prefs.edit().putBoolean("original",original).apply();
                    if (movie) schedule();
                }
                case 3 -> {
                    if (movie) {
                        boolean desired = !torch;
                        int id = generation;
                        ListenableFuture<Void> change = session.camera.getCameraControl().enableTorch(desired);
                        change.addListener(() -> {
                            if (generation != id) return;
                            try { change.get(); torch = desired; }
                            catch (Exception e) { message("조명을 조절할 수 없습니다"); }
                        },main);
                    } else {
                        high = !high;
                        prefs.edit().putBoolean("high",high).apply();
                        schedule();
                    }
                }
                case 4,5 -> {
                    String key = index == 4 ? "review" : "ask";
                    prefs.edit().putBoolean(key,!prefs.getBoolean(key,false)).apply();
                }
            }
        }).setNeutralButton("촬영 정보",(d,i) -> {
            if (session == null) return;
            StringBuilder report = new StringBuilder(Build.MANUFACTURER+" "+Build.MODEL+" · Android "+Build.VERSION.RELEASE);
            report.append("\n").append(session.lens.description()).append("\n입력 → 저장 영역 (px)\n")
                    .append(session.resolution()).append("\n\n기기 보고값\n").append(session.facts.describe())
                    .append("\n\n현재 방향의 카메라와 센서");
            for (CameraSession.Lens lens : lenses()) {
                report.append("\n").append(lens.description());
                ZoomState zoom = lens.info().getZoomState().getValue();
                if (zoom!=null && lens.physical()==null)
                    report.append("  ").append(CameraControls.format(zoom.getMinZoomRatio())).append("–")
                            .append(CameraControls.format(zoom.getMaxZoomRatio())).append("×");
            }
            report.append("\n\n센서 목록은 기기 공개값이며 실제 연결은 촬영 조합에 따라 달라집니다. 배율만으로 광학 전환을 판단할 수 없습니다.");
            new AlertDialog.Builder(this).setTitle("카메라 연결 정보").setMessage(report)
                    .setNeutralButton("정보 복사",(dialog,index) -> getSystemService(ClipboardManager.class)
                            .setPrimaryClip(ClipData.newPlainText("무제",report.toString())))
                    .setPositiveButton("닫기",null).show();
        }).show();
    }

    private void applyRotation() {
        int target = deviceDegrees == -1 ? ui.getDisplay().getRotation() : UseCase.snapToSurfaceRotation(deviceDegrees);
        if (session.photo != null) session.photo.setTargetRotation(target);
        else session.video.setTargetRotation(target);
    }

    private void shutter() {
        if (recording != null) { stopVideo(); return; }
        if (countdown) { cancelTimer(); return; }
        if (!free() || pending >= 3 || !allowed()) return;
        if (movie && processingVideo) return;
        if (timer > 0) {
            countdown = true;
            seconds = timer;
            panel(false);
            update();
            timerTick();
        } else {
            int token = generation;
            boolean video = movie;
            controls.afterZoom(() -> { if (generation==token && video==movie) shoot(); });
        }
    }

    private void timerTick() {
        if (!countdown) return;
        if (seconds == 0) {
            cancelTimer();
            if (free()) shoot();
        } else {
            ui.counter.setText(String.valueOf(seconds--));
            ui.counter.setVisibility(VISIBLE);
            ui.postDelayed(tick,1000);
        }
    }

    private void cancelTimer() {
        if (!countdown) return;
        countdown = false;
        ui.removeCallbacks(tick);
        ui.counter.setVisibility(GONE);
        update();
    }

    private void shoot() {
        if (!free() || pending>=3 || !allowed()) return;
        applyRotation();
        File file = PhotoFiles.target(this,movie);
        if (movie) { startVideo(file); return; }
        Recipe color = snapshot();
        boolean pair = original && !color.clean();
        ImageCapture.Metadata metadata = new ImageCapture.Metadata();
        metadata.setReversedHorizontal(facing == LENS_FACING_FRONT);
        OutputFileOptions target = new OutputFileOptions.Builder(file).setMetadata(metadata).build();
        taking = true;
        update();
        try {
            session.photo.takePicture(target,main,new OnImageSavedCallback() {
                @Override public void onCaptureStarted() {
                    ui.blink.setAlpha(.4f);
                    ui.blink.animate().alpha(0).setDuration(130).start();
                    ui.shutter.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                }
                @Override public void onImageSaved(OutputFileResults result) {
                    if (color.film()) {
                        frameNumber = frameNumber>=9999 ? 1 : frameNumber+1;
                        prefs.edit().putInt("number",frameNumber).apply();
                        ui.overlay.recipe = movie ? null : snapshot();
                        ui.overlay.invalidate();
                    }
                    save(file,color,pair);
                    endCapture();
                }
                @Override public void onError(ImageCaptureException error) {
                    file.delete();
                    message("사진이 저장되지 않았습니다. 다시 촬영해 주세요");
                    endCapture();
                }
            });
        } catch (RuntimeException failure) {
            message("사진 촬영 실패");
            endCapture();
        }
    }

    @SuppressLint("MissingPermission")
    private void startVideo(File file) {
        panel(false);
        try {
            float[] dual = original && !noEffect ? look.matrix(strength) : null;
            PendingRecording start = session.video.getOutput().prepareRecording(this,
                    new FileOutputOptions.Builder(file).build());
            if (audio && granted(RECORD_AUDIO)) start = start.withAudioEnabled();
            recording = start.start(main,event -> {
                if (event instanceof VideoRecordEvent.Finalize done) {
                    recording = null;
                    stopping = false;
                    ui.counter.setVisibility(GONE);
                    if (!done.hasError() || (file.length()>0 &&
                            (done.getError()==VideoRecordEvent.Finalize.ERROR_SOURCE_INACTIVE ||
                             done.getError()==VideoRecordEvent.Finalize.ERROR_INSUFFICIENT_STORAGE))) {
                        if (dual == null) save(file,null,false);
                        else {
                            processingVideo = true;
                            message("동영상 사본을 현상합니다");
                            VideoCopy.develop(this,file,dual,copy -> {
                                processingVideo = false;
                                if (copy == null) message("영상 필터 처리 실패 · 원본을 저장합니다");
                                save(file,null,false);
                                if (copy != null) save(copy,null,false);
                            });
                        }
                        if (done.hasError()) message("녹화가 중단되어 촬영한 부분까지 저장합니다");
                    } else {
                        if (file.length()>0) retain(file);
                        message("녹화를 완료할 수 없습니다");
                    }
                    endCapture();
                } else {
                    long time = event.getRecordingStats().getRecordedDurationNanos()/1000000000L;
                    ui.counter.setText(String.format(Locale.US,"●  %02d:%02d",time/60,time%60));
                    ui.counter.setVisibility(VISIBLE);
                }
            });
        } catch (RuntimeException failure) {
            message("녹화를 시작할 수 없습니다");
        }
        update();
    }

    private void stopVideo() {
        if (recording == null || stopping) return;
        stopping = true;
        recording.stop();
        update();
    }

    private void endCapture() {
        taking = false;
        update();
        if (rebind) schedule();
    }

    private void retain(File file) {
        if (!file.getName().startsWith("retry_")) file.renameTo(new File(getFilesDir(),"retry_"+file.getName()));
    }

    private void save(File file, Recipe recipe, boolean pair) {
        boolean preview = recipe != null && prefs.getBoolean("review",false);
        boolean confirm = preview || (recipe != null && prefs.getBoolean("ask",false));
        if (confirm) reviewing = true;
        pending++;
        update();
        IO.execute(() -> {
            File edited;
            try { edited = PhotoFiles.render(file,recipe); }
            catch (IOException | RuntimeException | OutOfMemoryError error) {
                main.execute(() -> message("현상 실패 · 원본만 사용할 수 있습니다"));
                edited = file;
            }
            File output = edited;
            if (confirm) {
                Bitmap image = preview ? PhotoFiles.sample(output,1280) : null;
                main.execute(() -> review(file,output,pair,image));
            } else publish(file,output,pair);
        });
    }

    private void review(File file,File edited,boolean pair,Bitmap image) {
        if (isFinishing() || isDestroyed()) {
            retain(file);
            if (edited != file) retain(edited);
            return;
        }
        AlertDialog.Builder prompt = new AlertDialog.Builder(this).setTitle("사진을 저장할까요?")
                .setCancelable(false)
                .setPositiveButton("저장",(d,i) -> {
                    reviewing = false;
                    update();
                    IO.execute(() -> publish(file,edited,pair));
                }).setNegativeButton("다시 촬영",(d,i) -> {
                    file.delete();
                    if (edited!=file) edited.delete();
                    reviewing = false;
                    pending--;
                    update();
                });
        if (image!=null) {
            ImageView photo = new ImageView(this);
            photo.setAdjustViewBounds(true);
            photo.setImageBitmap(image);
            prompt.setView(photo);
        }
        prompt.show();
    }

    private void publish(File file,File edited,boolean pair) {
        Uri uri = null;
        String warning = null;
        try {
            uri = PhotoFiles.publish(getContentResolver(),edited);
            if (edited != file && pair) PhotoFiles.publish(getContentResolver(),file);
            file.delete();
        } catch (IOException | RuntimeException error) {
            retain(file);
            if (uri == null && edited != file) retain(edited);
            warning = uri == null ? "저장 실패 · 촬영 설정에서 저장을 다시 시도하세요"
                    : "필터 사진 저장 완료 · 원본은 촬영 설정에서 다시 저장하세요";
        } finally {
            if (edited != file) edited.delete();
        }
        Uri result = uri;
        String notice = warning;
        if (result != null) prefs.edit().putString("recent",result.toString()).apply();
        main.execute(() -> {
            pending--;
            if (isDestroyed()) return;
            if (notice != null) message(notice);
            if (result != null) thumbnail(result);
            update();
        });
    }

    private void thumbnail(Uri uri) {
        last = uri;
        IO.execute(() -> {
            try {
                Bitmap bitmap = PhotoFiles.thumbnail(getContentResolver(),uri);
                main.execute(() -> {
                    if (!uri.equals(last) || isDestroyed() || bitmap == null) return;
                    ui.recent.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    ui.recent.setImageBitmap(bitmap);
                });
            } catch (IOException | RuntimeException ignored) {
                // A gallery app may have moved or deleted the previously saved item.
                main.execute(() -> {
                    if (!uri.equals(last)) return;
                    last = null;
                    ui.recent.setScaleType(ImageView.ScaleType.CENTER);
                    ui.recent.setImageDrawable(ui.new Symbol(ALBUM,WHITE));
                });
            }
        });
    }

    private void openRecent() {
        startActivity(new Intent(this,GalleryActivity.class));
    }

    private void message(String text) {
        Toast.makeText(getApplicationContext(),text,Toast.LENGTH_SHORT).show();
    }
}
