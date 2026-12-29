package dev.kcw.camera;

/** Values from lib/filters. The channel transform follows CameraFilters.mixedMatrix. */
enum Look {
    CLEAN("원본","원본",0,0,0,0,0,0,0,0,0,0,0,0,0,0,0),
    CRISP("S · Crisp","S  Crisp",-.05f,14,-12,5,5,-12,-6,1,8,2,0,6,0,0,0),
    PORTRAIT("C · Portrait","C  Portrait",.12f,-4,-18,12,4,-4,7,4,10,-3,0,-3,0,0,0),
    VIVID("N · Vivid","N  Vivid",.03f,12,-8,2,8,-14,2,-3,18,9,0,7,0,0,0),
    LIGHTROOM("My Lightroom 01","01  Lightroom",.10f,8,8,-3,10,-8,2,-1,20,-6,0,0,0,0,0),
    BLUE("Blue Hour","02  Blue Hour",-.22f,16,-35,10,-18,-19,-24,6,-5,-19,3,6,5,-16,9),
    AMBER("Amber 98","03  Amber 98",.22f,-21,-30,25,-12,21,22,7,5,-12,-8,-12,-9,-10,14),
    NOIR("Noir 400","04  Noir 400",-.08f,34,-22,-15,21,-32,0,0,-100,-100,18,22,11,-24,25);

    final String label, shortName;
    final float highlights, shadows, whites, blacks, detail, dehaze, vignette, grain;
    private final float[] full = new float[20];

    Look(String label,String shortName,float exposure,float contrast,float highlights,float shadows,
         float whites,float blacks,float temperature,float tint,float vibrance,float saturation,
         float texture,float clarity,float dehaze,float vignette,float grain) {
        this.label = label;
        this.shortName = shortName;
        this.highlights = highlights;
        this.shadows = shadows;
        this.whites = whites;
        this.blacks = blacks;
        this.detail = (texture + clarity) / 80f;
        this.dehaze = dehaze;
        this.vignette = vignette;
        this.grain = grain;
        float k = 1 + contrast/100, sat = Math.max(0,1+(saturation+vibrance*.45f)/100);
        float bias = 128*(1-k)+35*exposure+.1f*(whites+blacks);
        float[] weight = {.2126f,.7152f,.0722f};
        for (int i=0; i<3; i++) {
            for (int j=0; j<3; j++) full[5*i+j] = k*((i==j ? sat : 0)+(1-sat)*weight[j]);
            full[5*i+4] = bias + (i==1 ? tint*.4f : i==0 ? temperature*.5f : -temperature*.5f);
        }
        full[18] = 1;
    }

    boolean film() { return ordinal() >= LIGHTROOM.ordinal(); }

    float[] matrix(int percent) {
        if (this == CLEAN || percent <= 0) return null;
        float t = Math.min(100,percent)/100f;
        float[] result = new float[20];
        for (int i=0; i<20; i++) result[i] = t*full[i] + (i%6==0 ? 1-t : 0);
        return result;
    }

    static float[] shaderRows(float[] matrix) {
        if (matrix == null) matrix = CLEAN.full;
        float[] result = new float[12];
        for (int i=0; i<3; i++) {
            System.arraycopy(matrix,5*i,result,4*i,3);
            result[4*i+3] = matrix[5*i+4]/255f;
        }
        return result;
    }
}
