package dev.kcw.camera;

import androidx.camera.core.ZoomState;
import java.util.*;

/** Global field-of-view units. Only the primary camera's ratios are exact.
 * Other cameras use their reported intrinsic field, never fabricated focal lengths. */
final class ZoomTrack {
    record Band(int lens,float factor,float low,float high) {
        float clamp(float v) { return Math.max(low,Math.min(high,v)); }
        float local(float v) { return clamp(v)/factor; }
    }
    private final List<Float> nativeFields=new ArrayList<>();
    private final List<Band> bands = new ArrayList<>();
    final Band base;
    float low, high;

    ZoomTrack(float min,float max) {
        base = new Band(0,1,min,max);
        bands.add(base);
        low=min;
        high=max;
    }

    static ZoomTrack from(List<CameraSession.Lens> list, Set<String> failed) {
        ZoomState primary = list.get(0).info().getZoomState().getValue();
        ZoomTrack track = primary==null ? new ZoomTrack(1,1)
                : new ZoomTrack(primary.getMinZoomRatio(),primary.getMaxZoomRatio());
        for (int i=1;i<list.size();i++) {
            CameraSession.Lens lens=list.get(i);
            if (failed.contains(lens.key())) continue;
            float f=lens.factor();
            if (!Float.isFinite(f) || f<=0 || (f>.91f && f<1.15f)) continue;
            ZoomState own=lens.info().getZoomState().getValue();
            boolean pinned=lens.physical()!=null || own==null;
            // A forced physical stream does not imply zoom support on the child.
            track.add(i,f,pinned ? 1 : own.getMinZoomRatio(),pinned ? 1 : own.getMaxZoomRatio(),
                    pinned || CameraSession.childOf(list.get(0).info(),lens.id()));
        }
        return track;
    }

    void add(int index,float factor,float min,float max,boolean logicalChild) {
        // A primary logical stream can already route to its own child. A separate
        // public telephoto, however, may offer detail beyond a digital crop.
        if (factor>=base.low && factor<=base.high && (logicalChild || factor<1)) {
            nativeFields.add(factor);
            return;
        }
        for (Band b:bands) if (CameraControls.format(b.factor).equals(CameraControls.format(factor))) return;
        Band band=new Band(index,factor,min*factor,max*factor);
        bands.add(band);
        low=Math.min(low,band.low);
        high=Math.max(high,band.high);
    }

    Band band(int lens) {
        for (Band b:bands) if (b.lens==lens) return b;
        return base;
    }

    Band resolve(float value) {
        // Prefer seamless HAL zoom over a camera rebind. In a gap pick the nearer
        // available field in log space, never display an in-between focal length.
        Band best=base;
        double error=Double.POSITIVE_INFINITY;
        for (Band band:bands) {
            double delta=Math.abs(Math.log(band.clamp(value)/value));
            boolean tele=delta==0 && error==0 && value>=band.factor && band.factor>best.factor;
            if (delta<error || tele) { error=delta; best=band; }
        }
        return best;
    }

    List<Float> stops() {
        List<Float> values=new ArrayList<>(CameraSession.stops(base.low,base.high));
        if (bands.size()>1 && values.isEmpty()) values.add(base.low);
        List<Float> preferred=new ArrayList<>(nativeFields);
        for (Band b:bands) if (b!=base && resolve(b.factor)==b) preferred.add(b.factor);
        for (float f:preferred) {
            values.removeIf(v -> CameraControls.format(v).equals(CameraControls.format(f)));
            values.add(f);
        }
        Collections.sort(values);
        // Prioritize real endpoints and native fields over intermediate digital presets.
        for (float optional:new float[]{5,3,2})
            if (values.size()>5 && !preferred.contains(optional) && optional!=low && optional!=high) values.remove(Float.valueOf(optional));
        return values;
    }
}
