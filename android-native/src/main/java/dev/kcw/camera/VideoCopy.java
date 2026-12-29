package dev.kcw.camera;

import android.content.Context;
import android.net.Uri;
import androidx.annotation.OptIn;
import androidx.media3.common.MediaItem;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.effect.RgbMatrix;
import androidx.media3.transformer.*;
import java.io.File;
import java.util.Collections;
import java.util.function.Consumer;

/** In dual-save mode CameraX records a clean stream. Transform only the copy. */
@OptIn(markerClass = UnstableApi.class)
final class VideoCopy {
    static void develop(Context context,File input,float[] color,Consumer<File> finish) {
        File output = PhotoFiles.target(context,true);
        float[] rgba = new float[16];
        for (int i=0; i<3; i++) {
            for (int j=0; j<3; j++) rgba[j*4+i] = color[5*i+j];
            rgba[12+i] = color[5*i+4]/255f;
        }
        rgba[15] = 1;
        try {
            RgbMatrix matrix = (timestamp,hdr) -> rgba;
            EditedMediaItem item = new EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(input)))
                    .setEffects(new Effects(Collections.emptyList(),Collections.singletonList(matrix))).build();
            new Transformer.Builder(context.getApplicationContext()).addListener(new Transformer.Listener() {
                @Override public void onCompleted(Composition c,ExportResult r) { finish.accept(output); }
                @Override public void onError(Composition c,ExportResult r,ExportException e) {
                    output.delete();
                    finish.accept(null);
                }
            }).build().start(item,output.getAbsolutePath());
        } catch (RuntimeException error) {
            output.delete();
            finish.accept(null);
        }
    }
}
