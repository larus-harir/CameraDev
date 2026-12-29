package dev.kcw.camera;

import android.hardware.camera2.CaptureRequest;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
import static androidx.camera.core.ImageCapture.*;

public class PolicyTest {
    @Test public void flashNeverDefaultsToAuto() {
        int[] modes = {CaptureRequest.CONTROL_AE_MODE_ON, CaptureRequest.CONTROL_AE_MODE_ON_AUTO_FLASH};
        assertEquals(Arrays.asList(FLASH_MODE_OFF),CameraSession.modes(false,modes));
        assertEquals(Arrays.asList(FLASH_MODE_OFF),CameraSession.modes(true,null));
        assertEquals(Arrays.asList(FLASH_MODE_OFF,FLASH_MODE_ON),CameraSession.modes(true,new int[]{1}));
        assertEquals(Arrays.asList(FLASH_MODE_OFF,FLASH_MODE_AUTO,FLASH_MODE_ON),CameraSession.modes(true,modes));
    }

    @Test public void zoomStaysInsideHardwareRange() {
        assertTrue(CameraSession.stops(1,1).isEmpty());
        assertEquals(Arrays.asList(1f,1.4f),CameraSession.stops(1,1.4f));
        assertEquals(Arrays.asList(.63f,1f,2f),CameraSession.stops(.63f,2.9f));
        assertEquals(Arrays.asList(1f,2f,3f,5f),CameraSession.stops(1,10));
    }

    @Test public void originalBypassesBitmapPipeline() {
        assertNull(Look.CLEAN.matrix(100));
        for (Look look : Look.values()) assertNull(look.matrix(0));
    }

    @Test public void shaderAndExportAgreeAcrossStrengths() {
        for (Look look : Look.values()) for (int strength : new int[]{0,1,50,80,100}) {
            float[] a = look.matrix(strength), b = Look.shaderRows(a);
            for (int r : new int[]{0,55,255}) for (int g : new int[]{0,145,255}) for (int blue : new int[]{0,204,255}) {
                float[] pixel = {r,g,blue};
                for (int channel=0;channel<3;channel++) {
                    int i = 4*channel,j = 5*channel;
                    float preview = (b[i]*(r/255f)+b[i+1]*(g/255f)+b[i+2]*(blue/255f)+b[i+3])*255;
                    float jpeg = a == null ? pixel[channel] : a[j]*r+a[j+1]*g+a[j+2]*blue+a[j+4];
                    assertEquals(jpeg,preview,.001f);
                }
            }
        }
    }

    @Test public void monochromeHasEqualChannels() {
        float[] noir = Look.NOIR.matrix(100);
        for (int k = 0; k < 5; k++) {
            assertEquals(noir[k],noir[5+k],0);
            assertEquals(noir[k],noir[10+k],0);
        }
    }
}
