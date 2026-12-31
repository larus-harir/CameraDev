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
        float[] noir = Look.HP5.matrix(100);
        for (int k = 0; k < 5; k++) {
            assertEquals(noir[k],noir[5+k],0);
            assertEquals(noir[k],noir[10+k],0);
        }
    }

    @Test public void calibratedLensFieldAndPinchStops() {
        assertEquals(24f,CameraSession.equivalent(4f,6f),.001f);
        assertEquals(0,CameraSession.equivalent(4f,0),.001f);
        assertEquals(2f,CameraControls.slide(1,1,.6f,10),.001f);
        assertEquals(.6f,CameraControls.slide(1,-1,.6f,10),.001f);
        assertEquals(10f,CameraControls.slide(2,4,.6f,10),.001f);
        assertEquals("0.6",CameraControls.format(.57f));
        assertEquals(.57f,CameraSession.stops(.57f,8f).get(0),0);
        assertEquals(Arrays.asList(1f,2f),CameraSession.stops(.99f,2f));
        assertEquals("0.6",CameraControls.format(.63f));
        assertEquals("10",CameraControls.format(10));
        assertEquals("2.5",CameraControls.format(2.5f));
    }

    @Test public void savedKeysStillSelectTheirCameraFamily() {
        String[] old={"CRISP","PORTRAIT","VIVID","SNAP","LIGHTROOM","AMBER","GREEN","BLUE","ROSE","NOIR"};
        Look[] updated={Look.SONY,Look.CANON,Look.NIKON,Look.SONY,Look.ULTRA,Look.GOLD,Look.FUJI,Look.VISION,Look.PORTRA,Look.HP5};
        for (int i=0;i<old.length;i++) assertSame(updated[i],Look.restore(old[i],i>=4));
        for (Look style:Look.values()) assertSame(style,Look.restore(style.name(),style.film()));
        assertSame(Look.CLEAN,Look.restore("CLEAN",true));
        assertEquals(10,Look.values().length);
    }

    @Test public void bandsPreferLogicalZoomAndRespectGaps() {
        ZoomTrack track=new ZoomTrack(1,5);
        track.add(1,.57f,1,1,true);
        track.add(2,3,1,1,true);
        track.add(3,6,1,2,false);
        assertEquals(1,track.resolve(.63f).lens());
        assertEquals(.57f,track.resolve(.66f).clamp(.66f),0);
        assertEquals(0,track.resolve(.94f).lens());
        assertEquals(0,track.resolve(3).lens());
        assertEquals(3,track.resolve(9).lens());
        assertEquals(1.5f,track.resolve(9).local(9),0);
        assertEquals(12,track.high,0);
        assertEquals(5,track.stops().size());
        assertTrue(track.stops().contains(.57f));
        assertTrue(track.stops().contains(6f));
        ZoomTrack separate=new ZoomTrack(1,8);
        separate.add(1,3,1,6,false);
        assertEquals(0,separate.resolve(2.8f).lens());
        assertEquals(1,separate.resolve(3).lens());
        assertEquals(2,separate.resolve(6).local(6),0);
        assertEquals(18,separate.high,0);
        assertEquals(1,java.util.Collections.frequency(separate.stops(),3f));
        assertEquals(3,CameraControls.exposureIndex(0,58,58,1f/3,-6,6));
        assertEquals(-4,CameraControls.exposureIndex(0,-400,58,.5f,-4,4));
    }
}
