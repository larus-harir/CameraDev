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
        prefs = getSharedPreferences("camera",MODE_PRIVATE);
        SharedPreferences old = getSharedPreferences("FlutterSharedPreferences",MODE_PRIVATE);
        high = prefs.getBoolean("high",false);
        original = prefs.getBoolean("original",old.getBoolean("flutter.saveOriginalAlongsideFilter",false));
        strength = prefs.getInt("strength",80);
        look = Look.valueOf(prefs.getString("look","CLEAN"));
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
        ui.shutter.setOnClickListener(v -> shutter());
        ui.flash.setOnClickListener(v -> flash());
        ui.flip.setOnClickListener(v -> {
            if (!free()) return;
            facing = opposite();
            lensIndex = 0;
            schedule();
        });
        ui.ratio.setOnClickListener(v -> {
            if (!free() || movie) return;
            ratio = (ratio+1)%RATIOS.length;
            prefs.edit().putInt("ratio",ratio).apply();
            layoutMode();
        });
        ui.photo.setOnClickListener(v -> mode(false));
        ui.movie.setOnClickListener(v -> mode(true));
        ui.more.setOnClickListener(v -> { if (free()) settings(); });
        ui.recent.setOnClickListener(v -> openRecent());
        ui.filter.setOnClickListener(v -> {
            if (free()) panel(ui.tray.getVisibility() != VISIBLE);
        });
        ui.samples(chosen -> { if (free()) { look = chosen; applyColor(); } });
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
        super.onPause();
    }

    @Override protected void onStop() {
        disconnect();
        super.onStop();
    }

    private void disconnect() {
        generation++;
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
            List<CameraSession.Lens> list = CameraSession.cameras(provider,facing);
            if (list.isEmpty()) {
                facing = opposite();
                list = CameraSession.cameras(provider,facing);
            }
            if (list.isEmpty()) { problem(); return; }
            if (lensIndex >= list.size() || movie) lensIndex = 0;
            CameraSession.Lens lens = list.get(lensIndex);
            // Still preview goes straight to the TextureView. Video needs a shared
            // processor because the encoder cannot see the display's layer paint.
            if (movie && !noEffect) {
                effect = new FrameEffect(() -> main.execute(() -> {
                    if (token == generation) fallback(true);
                }));
                effect.setColor(look.matrix(strength));
            }
            ui.previewColor(movie || noEffect ? null : look.matrix(strength));
            session = new CameraSession(this,provider,ui.preview,lens,movie,ratio==1,high,effect,
                    prefs.getInt("flash."+lens.id(),FLASH_MODE_OFF));
            applyRotation();
            showFlash();
            ui.flip.setVisibility(CameraSession.cameras(provider,opposite()).isEmpty() ? INVISIBLE : VISIBLE);
            ui.filter.setVisibility(noEffect ? INVISIBLE : VISIBLE);
            controls.bind(session);
            CameraInfo info = session.camera.getCameraInfo();
            info.getZoomState().observe(this,controls::showZoom);
            info.getCameraState().observe(this,state -> {
                if (generation != token) return;
                if (state.getError() != null) {
                    ui.post(() -> { if (generation == token) fallback(false); });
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
        } else if (!noEffect) {
            noEffect = true;
            panel(false);
            ui.showLook(Look.CLEAN,0);
            message("필터 연결 실패 · 이번 세션은 원본으로 촬영합니다");
        } else if (movie) {
            movie = false;
            layoutMode();
            message("동영상을 사용할 수 없어 사진으로 돌아갑니다");
        } else { problem(); return; }
        schedule();
    }

    private int opposite() { return facing == LENS_FACING_BACK ? LENS_FACING_FRONT : LENS_FACING_BACK; }
    private boolean free() { return ready && resumed && !taking && !countdown && recording == null; }

    private void status(String text, OnClickListener action) {
        ui.status.setText(text);
        ui.status.setOnClickListener(action);
        ui.status.setVisibility(text == null ? GONE : VISIBLE);
        update();
    }

    private void update() {
        boolean active = free();
        for (View v : new View[]{ui.ratio,ui.more,ui.flip,ui.flash,ui.filter,ui.photo,ui.movie,ui.recent}) {
            v.setEnabled(active);
            v.setAlpha(active ? 1f : .38f);
        }
        boolean canShoot = (active && pending < 3) || countdown || (recording != null && !stopping);
        ui.shutter.setEnabled(canShoot);
        ui.shutter.setAlpha(canShoot ? 1f : .45f);
        ui.setMode(movie,recording != null);
        if (countdown) ui.shutter.setContentDescription("타이머 취소");
        ui.recent.setAlpha(pending > 0 ? .55f : 1f);
    }

    private void mode(boolean video) {
        if (!free() || movie == video) return;
        movie = video;
        lensIndex = 0;
        layoutMode();
    }

    private void layoutMode() {
        panel(false);
        ui.ratio.setText(movie ? "9:16" : RATIOS[ratio]);
        ui.ratio.setClickable(!movie);
        ui.ratio.setContentDescription("화면 비율 " + ui.ratio.getText());
        ui.aspect(movie ? ASPECTS[1] : ASPECTS[ratio]);
        ui.setMode(movie,false);
        schedule();
    }

    private void panel(boolean open) {
        ui.tray.setVisibility(open ? VISIBLE : GONE);
        ui.zoomScroll.setVisibility(open || ui.zoom.getChildCount()==0 ? GONE : VISIBLE);
        if (open) ui.sampleScroll.post(() -> ui.sampleScroll.smoothScrollTo(
                ui.dp(72)*look.ordinal() - ui.sampleScroll.getWidth()/2 + ui.dp(36),0));
    }

    private void applyColor() {
        ui.showLook(look,strength);
        prefs.edit().putString("look",look.name()).putInt("strength",strength).apply();
        float[] matrix = look.matrix(strength);
        if (effect != null) effect.setColor(matrix);
        if (!movie && !noEffect) ui.previewColor(matrix);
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
        prefs.edit().putInt("flash."+session.lens.id(),next).apply();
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
        List<CameraSession.Lens> lenses = CameraSession.cameras(provider,facing);
        List<String> items = new ArrayList<>();
        items.add("격자선    " + (ui.overlay.grid ? "켬" : "끔"));
        items.add("타이머    " + (timer==0 ? "끔" : timer+"초"));
        if (!movie) {
            items.add("해상도 우선    " + (high ? "켬" : "끔"));
            items.add("필터 사용 시 원본도 저장    " + (original ? "켬" : "끔"));
            if (lenses.size()>1) items.add("렌즈 선택    " + session.lens.description());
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
                    high = !high;
                    prefs.edit().putBoolean("high",high).apply();
                    schedule();
                }
                case 3 -> {
                    original = !original;
                    prefs.edit().putBoolean("original",original).apply();
                }
                case 4 -> new AlertDialog.Builder(this).setTitle("카메라와 물리 센서").setSingleChoiceItems(
                        lenses.stream().map(CameraSession.Lens::description).toArray(String[]::new),lensIndex,(d,i) -> {
                            d.dismiss();
                            lensIndex = i;
                            schedule();
                        }).setNegativeButton("취소",null).show();
            }
        }).setNeutralButton("촬영 정보",(d,i) -> {
            if (session == null) return;
            new AlertDialog.Builder(this).setTitle("카메라 연결 정보")
                    .setMessage(session.lens.description()+"\n\n입력 → 저장 영역 (px)\n"+session.resolution()
                            +"\n\n기기 보고값\n"+session.facts.describe()
                            +"\n\n배율은 현재 카메라의 줌 값입니다. 센서 전환은 기기가 결정할 수 있습니다.")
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
        if (timer > 0) {
            countdown = true;
            seconds = timer;
            panel(false);
            update();
            timerTick();
        } else shoot();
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
        applyRotation();
        File file = PhotoFiles.target(this,movie);
        if (movie) { startVideo(file); return; }
        float[] color = noEffect ? null : look.matrix(strength);
        boolean pair = original && color != null;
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
                        save(file,null,false);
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

    private void save(File file, float[] color, boolean pair) {
        pending++;
        update();
        IO.execute(() -> {
            File edited = null;
            Uri uri = null;
            String warning = null;
            try {
                try {
                    edited = PhotoFiles.render(file,color);
                } catch (IOException | RuntimeException | OutOfMemoryError error) {
                    warning = "필터 처리 실패 · 원본으로 저장했습니다";
                    edited = file;
                }
                uri = PhotoFiles.publish(getContentResolver(),edited);
                if (edited != file && pair) PhotoFiles.publish(getContentResolver(),file);
                file.delete();
            } catch (IOException | RuntimeException error) {
                retain(file);
                warning = uri == null ? "저장 실패 · 촬영 설정에서 원본 저장을 다시 시도하세요"
                        : "필터 사진 저장 완료 · 원본은 촬영 설정에서 다시 저장하세요";
            } finally {
                if (edited != null && edited != file) edited.delete();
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
        try {
            if (last == null) startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_GALLERY));
            else startActivity(new Intent(Intent.ACTION_VIEW,last).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
        } catch (ActivityNotFoundException | SecurityException error) {
            message(last == null ? "최근 촬영한 사진이 없습니다" : "갤러리 앱에서 파일을 열 수 없습니다");
        }
    }

    private void message(String text) {
        Toast.makeText(getApplicationContext(),text,Toast.LENGTH_SHORT).show();
    }
}
