package dev.kcw.camera;

import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.view.*;
import android.widget.*;
import androidx.activity.ComponentActivity;
import androidx.activity.OnBackPressedCallback;
import androidx.core.view.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import static android.provider.MediaStore.MediaColumns.*;
import static android.view.ViewGroup.LayoutParams.*;
import static dev.kcw.camera.Finder.*;

public final class GalleryActivity extends ComponentActivity {
    private record Shot(Uri uri,boolean video,long date,long id) {}
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final List<Shot> shots = new ArrayList<>();
    private LinearLayout root;
    private GridView grid;
    private TextView title,action,back;
    private VideoView player;
    private ImageView photo;
    private File input;
    private Bitmap source;
    private Look look;
    private int strength, generation;
    private volatile int previewId;
    private boolean detail, saving;
    private final Runnable refresh = this::render;
    // The camera can finish publishing after the user has already opened the album.
    private final SharedPreferences.OnSharedPreferenceChangeListener onSave = (prefs,key) -> {
        if ("recent".equals(key) && !detail && !isDestroyed()) album();
    };
    private final android.util.LruCache<Uri,Bitmap> cache = new android.util.LruCache<>(48);

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        WindowCompat.setDecorFitsSystemWindows(getWindow(),false);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xff0c0d0e);
        ViewCompat.setOnApplyWindowInsetsListener(root,(v,insets) -> {
            var safe = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            v.setPadding(safe.left,safe.top,safe.right,safe.bottom);
            return insets;
        });
        setContentView(root);
        LinearLayout header = new LinearLayout(this);
        header.setBackgroundColor(0xff0c0d0e);
        root.addView(header,MATCH_PARENT,dp(56));
        back = button("닫기");
        back.setOnClickListener(v -> leave());
        title = button("무제");
        title.setTextColor(WHITE);
        action = button("불러오기");
        header.addView(back,dp(80),MATCH_PARENT);
        header.addView(title,new LinearLayout.LayoutParams(0,MATCH_PARENT,1));
        header.addView(action,dp(100),MATCH_PARENT);
        getOnBackPressedDispatcher().addCallback(this,new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() { leave(); }
        });
        getSharedPreferences("camera",MODE_PRIVATE).registerOnSharedPreferenceChangeListener(onSave);
        album();
    }

    private int dp(int n) { return Math.round(n*getResources().getDisplayMetrics().density); }

    private TextView button(String text) {
        TextView b = new TextView(this);
        b.setText(text);
        b.setGravity(Gravity.CENTER);
        b.setTextColor(GOLD);
        b.setTextSize(14);
        b.setFocusable(true);
        return b;
    }

    private void leave() {
        if (saving) return;
        if (detail) album();
        else finish();
    }

    private void reset() {
        generation++;
        previewId++;
        root.removeCallbacks(refresh);
        if (player!=null) player.stopPlayback();
        player = null;
        source = null;
        if (input!=null) input.delete();
        input = null;
        root.removeViews(1,root.getChildCount()-1);
    }

    private void album() {
        reset();
        detail = false;
        title.setText("무제");
        back.setText("닫기");
        action.setText("불러오기");
        action.setEnabled(true);
        action.setAlpha(1f);
        action.setOnClickListener(v -> startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .setType("image/*").addCategory(Intent.CATEGORY_OPENABLE),1));
        grid = new GridView(this);
        grid.setNumColumns(3);
        grid.setHorizontalSpacing(dp(2));
        grid.setVerticalSpacing(dp(2));
        root.addView(grid,new LinearLayout.LayoutParams(MATCH_PARENT,0,1));
        int token = generation;
        io.execute(() -> {
            List<Shot> list = new ArrayList<>();
            try {
                scan(list,false);
                scan(list,true);
            } catch (RuntimeException error) { notifyUser("목록에 없는 사진은 불러오기로 열어 주세요"); }
            list.sort(Comparator.comparingLong(Shot::date).thenComparingLong(Shot::id).reversed());
            runOnUiThread(() -> {
                if (generation!=token) return;
                shots.clear();
                shots.addAll(list);
                if (shots.isEmpty()) {
                    grid.setVisibility(View.GONE);
                    root.addView(button("아직 촬영한 사진이 없습니다"),MATCH_PARENT,MATCH_PARENT);
                } else {
                    grid.setAdapter(new Album());
                    grid.setOnItemClickListener((p,v,i,id) -> open(shots.get(i)));
                }
            });
        });
    }

    private void scan(List<Shot> list,boolean video) {
        Uri collection = video ? MediaStore.Video.Media.EXTERNAL_CONTENT_URI : MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
        String where = Build.VERSION.SDK_INT>=29 ? RELATIVE_PATH+" IN (?,?)" : "("+DATA+" LIKE ? OR "+DATA+" LIKE ?)";
        String path = Build.VERSION.SDK_INT>=29 ? "DCIM/Untitled/" : "%/DCIM/Untitled/%";
        try (Cursor c = getContentResolver().query(collection,new String[]{_ID,DATE_ADDED},where,new String[]{path,path.replace("Untitled","Gyeol")},null)) {
            if (c!=null) while (c.moveToNext()) {
                long id = c.getLong(0);
                list.add(new Shot(ContentUris.withAppendedId(collection,id),video,c.getLong(1),id));
            }
        }
    }

    private final class Album extends BaseAdapter {
        public int getCount() { return shots.size(); }
        public Shot getItem(int i) { return shots.get(i); }
        public long getItemId(int i) { return i; }
        public View getView(int index,View recycled,ViewGroup parent) {
            FrameLayout cell = (FrameLayout)recycled;
            if (cell==null) {
                cell = new FrameLayout(GalleryActivity.this);
                ImageView image = new ImageView(GalleryActivity.this);
                image.setScaleType(ImageView.ScaleType.CENTER_CROP);
                cell.addView(image,MATCH_PARENT,MATCH_PARENT);
                cell.addView(button("▶"),dp(32),dp(32));
            }
            cell.setLayoutParams(new AbsListView.LayoutParams(MATCH_PARENT,Math.max(1,grid.getColumnWidth())));
            Shot shot = getItem(index);
            cell.setContentDescription((shot.video ? "동영상 " : "사진 ")+(index+1));
            cell.getChildAt(1).setFocusable(false);
            cell.getChildAt(1).setVisibility(shot.video ? View.VISIBLE : View.GONE);
            ImageView image = (ImageView)cell.getChildAt(0);
            image.setTag(shot);
            Bitmap hit = cache.get(shot.uri);
            image.setImageBitmap(hit);
            if (hit==null) io.execute(() -> {
                try {
                    Bitmap bitmap = PhotoFiles.thumbnail(getContentResolver(),shot.uri);
                    if (bitmap==null) return;
                    cache.put(shot.uri,bitmap);
                    runOnUiThread(() -> { if (image.getTag()==shot) image.setImageBitmap(bitmap); });
                } catch (IOException | RuntimeException ignored) {}
            });
            return cell;
        }
    }

    @Override protected void onActivityResult(int code,int result,Intent data) {
        super.onActivityResult(code,result,data);
        if (code==1 && result==RESULT_OK && data!=null && data.getData()!=null)
            open(new Shot(data.getData(),false,0,0));
    }

    private void open(Shot shot) {
        reset();
        detail = true;
        back.setText("목록");
        action.setText("");
        action.setOnClickListener(null);
        title.setText(shot.video ? "동영상" : "사진");
        if (shot.video) {
            player = new VideoView(this);
            player.setMediaController(new MediaController(this));
            root.addView(player,MATCH_PARENT,MATCH_PARENT);
            player.setVideoURI(shot.uri);
            player.start();
            return;
        }
        int token = generation;
        photo = new ImageView(this);
        photo.setBackgroundColor(0xff0c0d0e);
        photo.setAdjustViewBounds(true);
        root.addView(photo,new LinearLayout.LayoutParams(MATCH_PARENT,0,1));
        photo.setOnClickListener(v -> photo.setScaleType(photo.getScaleType()==ImageView.ScaleType.CENTER_CROP
                ? ImageView.ScaleType.FIT_CENTER : ImageView.ScaleType.CENTER_CROP));
        io.execute(() -> {
            File copy = new File(getCacheDir(),UUID.randomUUID()+".jpg");
            try {
                try (InputStream in = getContentResolver().openInputStream(shot.uri);
                     OutputStream out = new FileOutputStream(copy)) {
                    if (in==null) throw new IOException();
                    byte[] buf = new byte[65536];
                    int n;
                    while ((n=in.read(buf))!=-1) out.write(buf,0,n);
                }
                Bitmap bitmap = PhotoFiles.sample(copy,1920);
                if (bitmap==null) throw new IOException();
                runOnUiThread(() -> {
                    if (generation!=token) { copy.delete(); return; }
                    input = copy;
                    source = bitmap;
                    photo.setImageBitmap(source);
                    action.setText("편집");
                    action.setOnClickListener(v -> editor());
                });
            } catch (IOException | RuntimeException error) {
                copy.delete();
                runOnUiThread(() -> { if (generation==token) { album(); notifyUser("사진을 열 수 없습니다"); } });
            }
        });
    }

    private void editor() {
        look = Look.CLEAN;
        strength = 100;
        photo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        photo.setOnClickListener(null);
        title.setText("원본");
        action.setText("사본 저장");
        action.setEnabled(false);
        action.setAlpha(.4f);
        action.setOnClickListener(v -> export());
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        LinearLayout strip = new LinearLayout(this);
        scroll.addView(strip);
        for (Look style : Look.values()) {
            TextView item = button(style.label);
            item.setTextColor(style==look ? GOLD : MUTED);
            item.setPadding(dp(14),0,dp(14),0);
            strip.addView(item,WRAP_CONTENT,dp(48));
            item.setOnClickListener(v -> {
                if (saving) return;
                look = style;
                for (int i=0; i<strip.getChildCount(); i++) {
                    TextView choice = (TextView)strip.getChildAt(i);
                    choice.setTextColor(choice==v ? GOLD : MUTED);
                }
                queuePreview();
            });
        }
        root.addView(scroll,MATCH_PARENT,dp(48));
        SeekBar amount = new SeekBar(this);
        amount.setContentDescription("스타일 강도");
        amount.setProgress(100);
        amount.setOnSeekBarChangeListener(new CameraControls.Slider() {
            @Override void changed(int value) { if (!saving) { strength=value; queuePreview(); } }
        });
        root.addView(amount,MATCH_PARENT,dp(48));
    }

    private Recipe recipe() { return new Recipe(look,strength,look.film(),false,0,0); }

    private void queuePreview() {
        previewId++;
        action.setEnabled(false);
        action.setAlpha(.4f);
        float[] fast = look.matrix(strength);
        photo.setImageBitmap(source);
        photo.setColorFilter(fast==null ? null : new ColorMatrixColorFilter(fast));
        root.removeCallbacks(refresh);
        root.postDelayed(refresh,60);
    }

    private void render() {
        int token = previewId;
        Bitmap base = source;
        Recipe recipe = recipe();
        title.setText(recipe.clean() ? "원본" : look.label+"  "+strength+"%");
        io.execute(() -> {
            if (token!=previewId) return;
            Bitmap image;
            try {
                image = recipe.clean() ? base : base.copy(Bitmap.Config.ARGB_8888,true);
                recipe.apply(image,null);
            } catch (RuntimeException | OutOfMemoryError error) {
                notifyUser("미리보기를 만들 수 없습니다");
                return;
            }
            runOnUiThread(() -> {
                if (token!=previewId) return;
                photo.clearColorFilter();
                photo.setImageBitmap(image);
                action.setEnabled(!recipe.clean());
                action.setAlpha(recipe.clean() ? .4f : 1);
            });
        });
    }

    private void export() {
        saving = true;
        action.setEnabled(false);
        title.setText("현상 중");
        File file = input;
        Recipe snapshot = recipe();
        io.execute(() -> {
            File edited = null;
            try {
                edited = PhotoFiles.render(file,snapshot);
                Uri saved = PhotoFiles.publish(getContentResolver(),edited);
                getSharedPreferences("camera",MODE_PRIVATE).edit().putString("recent",saved.toString()).apply();
                notifyUser("사본을 저장했습니다");
                runOnUiThread(() -> { saving=false; if (!isDestroyed()) album(); });
            } catch (IOException | RuntimeException | OutOfMemoryError error) {
                notifyUser("사본 저장 실패 · 원본은 그대로입니다");
                runOnUiThread(() -> { saving=false; action.setEnabled(true); title.setText(snapshot.look().label); });
            } finally {
                if (edited!=null && edited!=file) edited.delete();
                if (isDestroyed()) file.delete();
            }
        });
    }

    private void notifyUser(String message) {
        runOnUiThread(() -> Toast.makeText(getApplicationContext(),message,Toast.LENGTH_SHORT).show());
    }

    @Override protected void onDestroy() {
        getSharedPreferences("camera",MODE_PRIVATE).unregisterOnSharedPreferenceChangeListener(onSave);
        if (saving) input = null;
        reset();
        io.shutdown();
        super.onDestroy();
    }
}
