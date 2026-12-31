package dev.kcw.camera;

import android.graphics.*;
import android.content.*;
import android.net.Uri;
import android.widget.*;
import org.robolectric.*;
import java.io.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;

/** Optional review sheets. STUDIO points at locally licensed photo fixtures, never packaged. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="ko-rKR-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ProofTest {
    private void screen(android.view.View view,int height,String name) throws Exception {
        int width=400;
        view.measure(android.view.View.MeasureSpec.EXACTLY | width,android.view.View.MeasureSpec.EXACTLY | height);
        view.layout(0,0,width,height);
        Bitmap image=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(image);
        canvas.drawColor(Finder.GRAPHITE);
        view.draw(canvas);
        save(image,"Render-"+name);
        if ("Gallery".equals(name)) assertNotEquals(image.getPixel(48,110),image.getPixel(170,130));
    }

    @Test public void settingsKeepConfirmationConsistent() throws Exception {
        try (var controller=Robolectric.buildActivity(CameraActivity.class).setup()) {
            CameraActivity app=controller.get();
            SharedPreferences prefs=app.getSharedPreferences("camera",0);
            prefs.edit().putBoolean("review",false).putBoolean("ask",false).apply();
            app.settings();
            ShootingSheet sheet=(ShootingSheet)org.robolectric.shadows.ShadowDialog.getLatestDialog();
            ScrollView scroll=(ScrollView)((android.view.ViewGroup)sheet.findViewById(android.R.id.content)).getChildAt(0);
            LinearLayout list=(LinearLayout)scroll.getChildAt(0);
            RadioGroup timer=(RadioGroup)list.getChildAt(1);
            timer.getChildAt(2).performClick();
            assertEquals(timer.getChildAt(2).getId(),timer.getCheckedRadioButtonId());
            list.getChildAt(2).performClick();
            list.getChildAt(3).performClick();
            Switch review=(Switch)list.getChildAt(6), ask=(Switch)list.getChildAt(7);
            review.performClick();
            assertFalse(ask.isEnabled());
            assertTrue(ask.isChecked());
            assertTrue(prefs.getBoolean("frame.false",false));
            assertTrue(prefs.getBoolean("grid",false));
            screen(scroll,565,"Settings");
            review.performClick();
            assertTrue(ask.isEnabled());
            assertFalse(ask.isChecked());
            ask.performClick();
            assertTrue(prefs.getBoolean("ask",false));
            sheet.dismiss();
        }
    }

    private void flush(GalleryActivity app) throws Exception {
        java.lang.reflect.Field field=GalleryActivity.class.getDeclaredField("io");
        field.setAccessible(true);
        ((java.util.concurrent.ExecutorService)field.get(app)).submit(() -> {}).get(8,java.util.concurrent.TimeUnit.SECONDS);
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
    }

    @Test public void albumToEditor() throws Exception {
        String folder=System.getenv("STUDIO");
        Assume.assumeNotNull(folder);
        int[] ids={7,1,2,6,4,8,3,0,5,9,10,11};
        Context app=RuntimeEnvironment.getApplication();
        ContentProvider media=new ContentProvider() {
            public boolean onCreate() { return true; }
            public String getType(Uri uri) { return "image/jpeg"; }
            public Uri insert(Uri u,ContentValues v) { throw new AssertionError(); }
            public int delete(Uri u,String s,String[] a) { throw new AssertionError(); }
            public int update(Uri u,ContentValues v,String s,String[] a) { throw new AssertionError(); }
            public android.os.ParcelFileDescriptor openFile(Uri uri,String mode) throws FileNotFoundException {
                File file=new File(folder,ContentUris.parseId(uri)+".jpg");
                return android.os.ParcelFileDescriptor.open(file,android.os.ParcelFileDescriptor.MODE_READ_ONLY);
            }
            public android.database.Cursor query(Uri uri,String[] keys,String s,String[] a,String order) {
                android.database.MatrixCursor c=new android.database.MatrixCursor(keys);
                if (uri.toString().contains("images")) for(int i=0;i<ids.length;i++)
                    if (new File(folder,ids[i]+".jpg").exists()) c.addRow(new Object[]{ids[i],100-i});
                return c;
            }
        };
        android.content.pm.ProviderInfo info=new android.content.pm.ProviderInfo();
        info.authority="media";
        media.attachInfo(app,info);
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("media",media);
        try (var controller=Robolectric.buildActivity(GalleryActivity.class).setup()) {
            GalleryActivity activity=controller.get();
            LinearLayout root=(LinearLayout)((android.view.ViewGroup)activity.findViewById(android.R.id.content)).getChildAt(0);
            // The test provider lacks Android's system thumbnail service.
            // Seed the album cache before the first adapter layout.
            java.lang.reflect.Field cacheField=GalleryActivity.class.getDeclaredField("cache");
            cacheField.setAccessible(true);
            @SuppressWarnings("unchecked")
            android.util.LruCache<Uri,Bitmap> cache=(android.util.LruCache<Uri,Bitmap>)cacheField.get(activity);
            for(int id:ids) {
                Bitmap image=BitmapFactory.decodeFile(folder+"/"+id+".jpg");
                if(image!=null) cache.put(ContentUris.withAppendedId(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI,id),
                    android.media.ThumbnailUtils.extractThumbnail(image,160,160));
            }
            flush(activity);
            screen(root,840,"Gallery");
            flush(activity);
            screen(root,840,"Gallery");
            GridView grid=(GridView)root.getChildAt(1);
            assertNotNull(((ImageView)((FrameLayout)grid.getChildAt(0)).getChildAt(0)).getDrawable());
            grid.performItemClick(grid.getChildAt(0),0,7);
            flush(activity);
            TextView action=(TextView)((LinearLayout)root.getChildAt(0)).getChildAt(2);
            assertEquals("편집",action.getText().toString());
            action.performClick();
            LinearLayout styles=(LinearLayout)((HorizontalScrollView)root.getChildAt(2)).getChildAt(0);
            styles.getChildAt(2).performClick();
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100));
            flush(activity);
            assertTrue(action.isEnabled());
            screen(root,840,"Editor");
        }
    }
    // Still fixtures are drawn into the real view hierarchy without CameraX.
    // These are controlled renders, distinct from emulator screen captures.
    @Test public void finderWithScene() throws Exception {
        String folder = System.getenv("STUDIO");
        Assume.assumeNotNull(folder);
        int w=400,h=840;
        for (Look look : new Look[]{Look.SONY,Look.GOLD,Look.FUJI}) {
            Finder ui = new Finder(org.robolectric.RuntimeEnvironment.getApplication());
            ui.samples(l -> {});
            ui.status.setVisibility(android.view.View.GONE);
            ui.setMode(false,false);
            ui.filmMode=look.film();
            ui.tray.setVisibility(look==Look.FUJI ? android.view.View.VISIBLE : android.view.View.GONE);
            ui.showLook(look,100);

            ui.flash.setText("OFF");
            ui.icon(ui.flash,Finder.OFF,"플래시 OFF",ui.ink());
            new InteractionTest.Rig(ui);
            ui.overlay.recipe=new Recipe(look,100,look.film(),true,1767268800000L,12);
            int exact=android.view.View.MeasureSpec.EXACTLY;
            ui.measure(android.view.View.MeasureSpec.makeMeasureSpec(w,exact),
                       android.view.View.MeasureSpec.makeMeasureSpec(h,exact));
            ui.layout(0,0,w,h);
            if (look==Look.FUJI) assertTrue(ui.stage.getTop()+ui.zoomScroll.getBottom()<=ui.tray.getTop());
            Bitmap source=BitmapFactory.decodeFile(folder+"/1.jpg");
            ui.swatches(source,Runnable::run);
            Bitmap scene=android.media.ThumbnailUtils.extractThumbnail(source,ui.stage.getWidth(),
                    ui.stage.getHeight()).copy(Bitmap.Config.ARGB_8888,true);
            new Recipe(look,100,look.film(),false,0,0).apply(scene,null);
            ui.preview.setBackground(new android.graphics.drawable.BitmapDrawable(ui.getResources(),scene));
            ui.measure(android.view.View.MeasureSpec.makeMeasureSpec(w,exact),
                       android.view.View.MeasureSpec.makeMeasureSpec(h,exact));
            ui.layout(0,0,w,h);
            Bitmap screen=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
            if (look==Look.FUJI) {
                android.view.View item=ui.samples.findViewWithTag(look);
                ui.sampleScroll.scrollTo(item.getLeft()+(item.getWidth()-ui.sampleScroll.getWidth())/2,0);
            }
            ui.draw(new Canvas(screen));
            save(screen,"Render-"+look.name());
            if (look==Look.SONY) {
                ui.meter.show(w*.45f,h*.31f,true,80,0);
                ui.meter.setAlpha(1);
                ui.meter.value(3,-6,6,1/3f,true);
                ui.draw(new Canvas(screen));
                save(screen,"Render-EV");
            }
        }
    }
    static void save(Bitmap image,String name) throws IOException {
        File dir = new File("build/reports/proof");
        dir.mkdirs();
        try (FileOutputStream stream = new FileOutputStream(new File(dir,name+".jpg"))) {
            assertTrue(image.compress(Bitmap.CompressFormat.JPEG,96,stream));
        }
    }

    @Test public void contactSheets() throws Exception {
        String folder=System.getenv("STUDIO");
        Assume.assumeNotNull(folder);
        String[] scenes={"Portrait","Landscape","Night","Interior","Backlight","City"};
        int[] keys={7,1,2,6,4,11};
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        for(int j=0;j<keys.length;j++) {
            Bitmap source=BitmapFactory.decodeFile(folder+"/"+keys[j]+".jpg");
            assertNotNull(source);
            int w=492,h=Math.round(w*source.getHeight()/(float)source.getWidth());
            Bitmap base=Bitmap.createScaledBitmap(source,w,h,true);
            int cols=h>w?4:3;
            Bitmap page=Bitmap.createBitmap(32+cols*(w+16),44+12/cols*(h+65),Bitmap.Config.ARGB_8888);
            Canvas c=new Canvas(page);
            c.drawColor(0xff171717);
            p.setColor(0xfffaf6eb);
            p.setTypeface(Typeface.create("serif",Typeface.ITALIC));
            p.setTextSize(64);
            c.drawText("Untitled",44,h*.48f,p);
            p.setTypeface(Typeface.MONOSPACE);
            p.setTextSize(24);
            p.setColor(0xffef996b);
            c.drawText("0"+(j+1)+"    /    "+scenes[j],46,h*.48f+54,p);
            p.setTextSize(18);
            p.setColor(0xffb9b9b9);
            c.drawText("DIGITAL  03      FILM  06    100%",46,h*.48f+102,p);
            int i=1;
            for(Look look:Look.values()) {
                Bitmap frame=base.copy(Bitmap.Config.ARGB_8888,true);
                new Recipe(look,100,look.film(),false,0,1).apply(frame,null);
                int x=24+i%cols*(w+16),y=26+i/cols*(h+65);
                c.drawBitmap(frame,x,y,null);
                p.setColor(look.swatch);
                c.drawRect(x,y+h+18,x+18,y+h+36,p);
                p.setTextSize(23);
                p.setColor(Color.WHITE);
                String type=look==Look.CLEAN?"SOURCE":look.film()?"F  /  "+look.label:"D  /  "+look.label;
                c.drawText(type,x+34,y+h+36,p);
                i++;
                frame.recycle();
            }
            int x=24+i%cols*(w+16),y=26+i/cols*(h+65);
            p.setTextSize(20);
            p.setColor(0xffa3ead5);
            c.drawText("D   /   DIGITAL",x+32,y+h*.45f,p);
            p.setColor(0xffffc780);
            c.drawText("F   /   FILM",x+32,y+h*.45f+38,p);
            p.setColor(0xffb9b9b9);
            c.drawText("Untitled  1.4     –     sRGB",x+32,y+h*.45f+96,p);
            save(page,scenes[j]);
            page.recycle();
            source.recycle();
            base.recycle();
        }
    }
}
