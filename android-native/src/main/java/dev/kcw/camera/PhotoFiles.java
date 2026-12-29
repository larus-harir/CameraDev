package dev.kcw.camera;

import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import androidx.exifinterface.media.ExifInterface;
import java.io.*;
import java.util.UUID;
import static android.provider.MediaStore.MediaColumns.*;
import static androidx.exifinterface.media.ExifInterface.*;

final class PhotoFiles {
    private static final String[] TAGS = {
        TAG_ORIENTATION, TAG_MAKE, TAG_MODEL, TAG_DATETIME, TAG_DATETIME_ORIGINAL,
        TAG_DATETIME_DIGITIZED, TAG_SUBSEC_TIME_ORIGINAL, TAG_OFFSET_TIME_ORIGINAL,
        TAG_EXPOSURE_TIME, TAG_F_NUMBER, TAG_PHOTOGRAPHIC_SENSITIVITY, TAG_FLASH,
        TAG_FOCAL_LENGTH, TAG_FOCAL_LENGTH_IN_35MM_FILM, TAG_WHITE_BALANCE, TAG_LENS_MODEL,
        TAG_EXPOSURE_BIAS_VALUE, TAG_EXPOSURE_MODE, TAG_METERING_MODE, TAG_DIGITAL_ZOOM_RATIO
    };

    static File target(Context context, boolean video) {
        return new File(context.getFilesDir(), (video ? "VID_" : "IMG_") + System.currentTimeMillis() + "_"
                + UUID.randomUUID().toString().substring(0,8) + (video ? ".mp4" : ".jpg"));
    }

    // Preserve the transformed CameraX JPEG byte for byte unless a color change was asked for.
    static File render(File input, Recipe recipe) throws IOException {
        if (recipe == null || recipe.clean()) return input;
        File output = new File(input.getParentFile(), input.getName().replace(".jpg", "_color.jpg"));
        try {
            writeColor(input,output,recipe);
            return output;
        } catch (IOException | RuntimeException | OutOfMemoryError error) {
            output.delete();
            throw error;
        }
    }

    private static void writeColor(File input, File output, Recipe recipe) throws IOException {
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inMutable = true;
        opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
        Bitmap image = BitmapFactory.decodeFile(input.getPath(), opts);
        if (image == null) throw new IOException("JPEG decode");
        try (FileOutputStream stream = new FileOutputStream(output)) {
            recipe.apply(image,new ExifInterface(input));
            if (!image.compress(Bitmap.CompressFormat.JPEG,97,stream)) throw new IOException("JPEG encode");
        } finally {
            image.recycle();
        }
        ExifInterface from = new ExifInterface(input), to = new ExifInterface(output);
        for (String key : TAGS) {
            String value = from.getAttribute(key);
            if (value != null) to.setAttribute(key,value);
        }
        to.saveAttributes();
    }

    static Bitmap sample(File file,int size) {
        try {
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getPath(),opts);
            opts.inJustDecodeBounds = false;
            opts.inSampleSize = 1;
            while (Math.max(opts.outWidth,opts.outHeight)/opts.inSampleSize > size) opts.inSampleSize *= 2;
            Bitmap bitmap = BitmapFactory.decodeFile(file.getPath(),opts);
            if (bitmap == null) return null;
            ExifInterface info = new ExifInterface(file);
            Matrix transform = new Matrix();
            if (info.isFlipped()) transform.postScale(-1,1);
            transform.postRotate(info.getRotationDegrees());
            return Bitmap.createBitmap(bitmap,0,0,bitmap.getWidth(),bitmap.getHeight(),transform,true);
        } catch (IOException | RuntimeException | OutOfMemoryError e) { return null; }
    }

    static Uri publish(ContentResolver resolver, File source) throws IOException {
        boolean video = source.getName().endsWith(".mp4");
        Uri collection = video ? MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                : MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
        ContentValues row = new ContentValues();
        row.put(DISPLAY_NAME, source.getName());
        row.put(MIME_TYPE,video ? "video/mp4" : "image/jpeg");
        if (Build.VERSION.SDK_INT >= 29) {
            row.put(RELATIVE_PATH, Environment.DIRECTORY_DCIM + "/Untitled");
            row.put(IS_PENDING,1);
        } else {
            File directory = new File(Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_DCIM),"Untitled");
            if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException("DCIM");
            row.put(DATA,new File(directory,source.getName()).getAbsolutePath());
        }
        if (source.length() == 0) throw new IOException("Empty file");
        Uri uri = resolver.insert(collection,row);
        if (uri == null) throw new IOException("MediaStore insert");
        try {
            try (InputStream in = new FileInputStream(source);
                 OutputStream out = resolver.openOutputStream(uri,"w")) {
                if (out == null) throw new IOException("MediaStore write");
                byte[] buffer = new byte[65536];
                int n;
                while ((n = in.read(buffer)) != -1) out.write(buffer,0,n);
            }
            if (Build.VERSION.SDK_INT >= 29) {
                row.clear();
                row.put(IS_PENDING,0);
                if (resolver.update(uri,row,null,null) != 1) throw new IOException("MediaStore finish");
            }
            return uri;
        } catch (IOException | RuntimeException error) {
            try { resolver.delete(uri,null,null); } catch (RuntimeException ignored) {}
            throw error;
        }
    }

    static Bitmap thumbnail(ContentResolver resolver, Uri uri) throws IOException {
        if (Build.VERSION.SDK_INT >= 29) {
            return resolver.loadThumbnail(uri,new android.util.Size(160,160),null);
        }
        if ("video".equals(uri.getPathSegments().get(1))) {
            return MediaStore.Video.Thumbnails.getThumbnail(resolver,ContentUris.parseId(uri),
                    MediaStore.Video.Thumbnails.MINI_KIND,null);
        }
        try (InputStream in = resolver.openInputStream(uri)) {
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inJustDecodeBounds = true;
            try (InputStream bounds = resolver.openInputStream(uri)) {
                BitmapFactory.decodeStream(bounds,null,opts);
            }
            opts.inJustDecodeBounds = false;
            opts.inSampleSize = 1;
            while (Math.max(opts.outWidth,opts.outHeight)/opts.inSampleSize > 360) opts.inSampleSize *= 2;
            Bitmap bitmap = BitmapFactory.decodeStream(in,null,opts);
            if (bitmap == null) return null;
            try (InputStream exif = resolver.openInputStream(uri)) {
                if (exif == null) return bitmap;
                ExifInterface info = new ExifInterface(exif);
                Matrix transform = new Matrix();
                if (info.isFlipped()) transform.postScale(-1,1);
                transform.postRotate(info.getRotationDegrees());
                return Bitmap.createBitmap(bitmap,0,0,bitmap.getWidth(),bitmap.getHeight(),transform,true);
            }
        }
    }
}
