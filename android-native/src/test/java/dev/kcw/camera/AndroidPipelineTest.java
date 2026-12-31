package dev.kcw.camera;

import android.content.*;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;
import org.robolectric.shadows.ShadowContentResolver;
import android.graphics.*;
import android.net.Uri;
import android.view.View;
import androidx.exifinterface.media.ExifInterface;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import java.io.*;
import java.nio.file.Files;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "ko-rKR-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class AndroidPipelineTest {
    private Context context;
    @Before public void setup() { context = RuntimeEnvironment.getApplication(); }

    @Test public void fullSizeJpegPreservesRotationAndDoesNotDoubleEncodeClean() throws Exception {
        File file = PhotoFiles.target(context,false);
        Bitmap bitmap = Bitmap.createBitmap(4032,3024,Bitmap.Config.ARGB_8888);
        bitmap.eraseColor(Color.rgb(212,102,46));
        try (FileOutputStream stream = new FileOutputStream(file)) {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG,98,stream));
        }
        bitmap.recycle();
        ExifInterface tags = new ExifInterface(file);
        tags.setAttribute(ExifInterface.TAG_ORIENTATION,"6");
        tags.setAttribute(ExifInterface.TAG_MODEL,"sample");
        tags.saveAttributes();
        byte[] before = Files.readAllBytes(file.toPath());
        assertSame(file,PhotoFiles.render(file,new Recipe(Look.CLEAN,100,false,false,0,1)));
        File edited = PhotoFiles.render(file,new Recipe(Look.HP5,100,true,false,0,1));
        assertArrayEquals(before,Files.readAllBytes(file.toPath()));
        Bitmap photo = BitmapFactory.decodeFile(edited.getPath());
        assertEquals(4032,photo.getWidth());
        assertEquals(3024,photo.getHeight());
        for (int y : new int[]{0,63,64,3023}) {
            int pixel = photo.getPixel(15,y);
            assertTrue(Color.red(pixel)>80 && Color.red(pixel)<155);
            assertEquals(Color.blue(pixel),Color.red(pixel),2);
        }
        int sum = 0;
        for (int y=1500;y<1516;y++) for(int x=2000;x<2016;x++) sum+=Color.red(photo.getPixel(x,y));
        assertEquals(126,sum/256f,5);
        assertEquals(90,new ExifInterface(edited).getRotationDegrees());
        assertEquals("sample",new ExifInterface(edited).getAttribute(ExifInterface.TAG_MODEL));
    }

    @Test public void grainAndToneAreRepeatableAndLooksDiffer() {
        Bitmap original = Bitmap.createBitmap(256,120,Bitmap.Config.ARGB_8888);
        for (int x=0;x<256;x++) for (int y=0;y<120;y++)
            original.setPixel(x,y,Color.rgb(x,y*2,255-x));
        java.util.Set<Integer> rendered = new java.util.HashSet<>();
        for (Look look : Look.values()) {
            Recipe style = new Recipe(look,100,look.film(),false,0,1);
            Bitmap a = original.copy(Bitmap.Config.ARGB_8888,true);
            Bitmap b = original.copy(Bitmap.Config.ARGB_8888,true);
            style.apply(a,null);
            style.apply(b,null);
            assertTrue(a.sameAs(b));
            int[] pixels = new int[256*120];
            a.getPixels(pixels,0,256,0,0,256,120);
            assertTrue(look.name(),rendered.add(java.util.Arrays.hashCode(pixels)));
        }
        Bitmap gray = original.copy(Bitmap.Config.ARGB_8888,true);
        gray.eraseColor(Color.GRAY);
        new Recipe(Look.HP5,100,true,false,0,1).apply(gray,null);
        int min=255,max=0;
        for(int x=100;x<150;x++) {
            int luma=Color.red(gray.getPixel(x,60));
            min=Math.min(min,luma);
            max=Math.max(max,luma);
        }
        assertTrue(max-min>12);
        int delta=0;
        for (int y=0;y<12;y++) for (int x=0;x<12;x++)
            delta+=Color.red(gray.getPixel(122+x,54+y))-Color.red(gray.getPixel(x,y));
        assertTrue(delta>6*144);
        for (int height:new int[]{1,63,64,65}) {
            Bitmap edge=Bitmap.createBitmap(1,height,Bitmap.Config.ARGB_8888);
            edge.eraseColor(Color.GRAY);
            Bitmap output=Recipe.sample(edge,Look.HP5);
            assertEquals(255,Color.alpha(output.getPixel(0,height-1)));
        }
    }

    @Test public void frameStaysUprightForExifRotationAndReflection() throws Exception {
        File file = PhotoFiles.target(context,false);
        Bitmap src = Bitmap.createBitmap(800,600,Bitmap.Config.ARGB_8888);
        src.eraseColor(Color.WHITE);
        try (FileOutputStream stream = new FileOutputStream(file)) {
            assertTrue(src.compress(Bitmap.CompressFormat.JPEG,97,stream));
        }
        for (int orientation : new int[]{1,2,3,4,5,6,7,8}) {
            ExifInterface exif = new ExifInterface(file);
            exif.setAttribute(ExifInterface.TAG_ORIENTATION,String.valueOf(orientation));
            exif.saveAttributes();
            File output = PhotoFiles.render(file,new Recipe(Look.CLEAN,100,false,true,0,1));
            Bitmap view = PhotoFiles.sample(output,1000);
            assertNotNull(view);
            int w=view.getWidth(),h=view.getHeight();
            int orange=0;
            for (int y=h-55;y<h;y++) for (int x=w-200;x<w;x++)
                if (Color.blue(view.getPixel(x,y))<160) orange++;
            assertTrue("EXIF "+orientation,orange>100);
            assertEquals(Color.WHITE,view.getPixel(20,20));
        }
    }

    @Test public void liveShaderAcceptsAllProfiles() {
        LiveTone shader = new LiveTone();
        for (Look style : Look.values()) if (style!=Look.CLEAN) {
            RenderEffect transform = RenderEffect.createColorFilterEffect(new ColorMatrixColorFilter(style.matrix(100)));
            assertNotNull(shader.effect(new Recipe(style,100,style.film(),false,0,0),360,480,transform));
        }
    }

    @Test public void corruptSourceIsNeverPublishedAsAnEdit() throws Exception {
        File input = PhotoFiles.target(context,false);
        Files.write(input.toPath(),new byte[]{3,1,4});
        assertThrows(IOException.class,() -> PhotoFiles.render(input,new Recipe(Look.GOLD,80,true,false,0,1)));
        assertEquals(3,input.length());
    }

    @Test public void galleryPublishIsAtomicAndRetainsSourceOnFailure() throws Exception {
        File file = PhotoFiles.target(context,false);
        Files.write(file.toPath(),new byte[]{1,2,3});
        class Gallery extends ContentProvider {
            boolean published, deleted, fail;
            File destination = PhotoFiles.target(context,false);
            public boolean onCreate() { return true; }
            public Uri insert(Uri collection,ContentValues values) {
                assertEquals(1,(int)values.getAsInteger(MediaStore.MediaColumns.IS_PENDING));
                return ContentUris.withAppendedId(collection,123);
            }
            public ParcelFileDescriptor openFile(Uri uri,String mode) throws FileNotFoundException {
                return ParcelFileDescriptor.open(destination,ParcelFileDescriptor.MODE_WRITE_ONLY |
                        ParcelFileDescriptor.MODE_CREATE | ParcelFileDescriptor.MODE_TRUNCATE);
            }
            public int update(Uri uri,ContentValues values,String selection,String[] args) {
                assertEquals(0,(int)values.getAsInteger(MediaStore.MediaColumns.IS_PENDING));
                published = !fail;
                return fail ? 0 : 1;
            }
            public int delete(Uri uri,String selection,String[] args) { deleted = true; return 1; }
            public String getType(Uri uri) { return "image/jpeg"; }
            public android.database.Cursor query(Uri u,String[] projection,String s,String[] args,String order) { return null; }
        }
        Gallery gallery = new Gallery();
        android.content.pm.ProviderInfo info = new android.content.pm.ProviderInfo();
        info.authority = "media";
        gallery.attachInfo(context,info);
        ShadowContentResolver.registerProviderInternal("media",gallery);
        assertEquals(123,ContentUris.parseId(PhotoFiles.publish(context.getContentResolver(),file)));
        assertArrayEquals(Files.readAllBytes(file.toPath()),Files.readAllBytes(gallery.destination.toPath()));
        assertTrue(gallery.published);
        assertFalse(gallery.deleted);
        gallery.fail = true;
        assertThrows(IOException.class,() -> PhotoFiles.publish(context.getContentResolver(),file));
        assertTrue(gallery.deleted);
        assertTrue(file.exists());
    }

    @Test public void deniedPermissionDisablesShutterAcrossBackground() {
        try (var controller = Robolectric.buildActivity(CameraActivity.class).setup()) {
            CameraActivity activity = controller.get();
            activity.onRequestPermissionsResult(1,new String[]{android.Manifest.permission.CAMERA},
                    new int[]{android.content.pm.PackageManager.PERMISSION_DENIED});
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
            android.view.ViewGroup root = activity.findViewById(android.R.id.content);
            Finder finder = (Finder)root.getChildAt(0);
            assertFalse(finder.shutter.isEnabled());
            assertTrue(finder.status.getText().toString().contains("권한"));
            controller.pause().stop().restart().start().resume();
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
            assertFalse(finder.shutter.isEnabled());
            assertTrue(finder.status.isClickable());
        }
    }

    @Test public void consecutiveShotsAreUnique() {
        assertTrue(PhotoFiles.target(context,false).getName().startsWith("IMG_"));
        assertTrue(PhotoFiles.target(context,true).getName().startsWith("VID_"));
        assertNotEquals(PhotoFiles.target(context,false),PhotoFiles.target(context,false));
    }

    @Test public void portraitSquareAndLandscapeKeepShutterAndFrame() throws Exception {
        for (int[] size : new int[][]{{360,760},{320,568},{760,360}}) {
            Finder ui = new Finder(context);
            ui.status.setVisibility(View.GONE);
            ui.samples(look -> {});
            ui.filmMode = false;
            ui.setMode(false,false);
            ui.flash.setText("OFF");
            ui.icon(ui.flash,Finder.OFF,"플래시 OFF",Finder.WHITE);
            for (float ratio : new float[]{4f/3,1f,16f/9}) {
                ui.aspect(ratio);
                for (boolean open : new boolean[]{false,true}) {
                    ui.tray.setVisibility(open ? View.VISIBLE : View.GONE);
                    ui.filmMode = open;
                    ui.showLook(open ? Look.VISION : Look.SONY,80);
                    assertEquals(open ? View.VISIBLE : View.GONE,ui.samples.findViewWithTag(Look.HP5).getVisibility());
                    assertEquals(open ? View.GONE : View.VISIBLE,ui.samples.findViewWithTag(Look.CANON).getVisibility());
                    int w = size[0],h = size[1];
                    ui.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),
                            View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
                    ui.layout(0,0,w,h);
                    int x = ui.preview.getWidth(), y = ui.preview.getHeight();
                    assertEquals(ratio,(float)Math.max(x,y)/Math.min(x,y),.01f);
                    assertTrue(ui.shutter.getWidth() >= ui.dp(72));
                    assertTrue(ui.bottom.getRight() <= w && ui.bottom.getBottom() <= h);
                    assertTrue(ui.tray.getHeight() <= ui.stage.getHeight());
                    if (w > h) assertTrue(ui.top.getRight() <= ui.stage.getLeft());
                    if (open) assertEquals(ui.dp(48),ui.strength.getHeight());
                    Bitmap screen = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
                    ui.draw(new Canvas(screen));
                    File out = new File("build/reports/finder-"+w+"-"+ratio+"-"+open+".png");
                    out.getParentFile().mkdirs();
                    try (FileOutputStream stream = new FileOutputStream(out)) {
                        assertTrue(screen.compress(Bitmap.CompressFormat.PNG,100,stream));
                    }
                }
            }
        }
    }
}
