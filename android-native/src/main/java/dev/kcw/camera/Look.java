package dev.kcw.camera;

/**
 * Enum keys are persisted by 1.2. Rows are the RGB channel mixer and pedestal
 * in 8-bit units. A second, luminance-indexed pass adds density and split tones.
 */
enum Look {
    CLEAN("원본",0xffc9c6bd,0,0,0,0,0,0,0,0,0,0,
            1,0,0,0, 0,1,0,0, 0,0,1,0),
    CRISP("Classic CCD",0xff4289fd,-7,1,0,0,0,0,0,-3,0,.32f,
            1.27f,-.12f,-.07f,-9, -.09f,1.20f,.01f,-9, -.03f,-.17f,1.26f,6),
    PORTRAIT("Soft CCD",0xffff9bad,19,-16,5,2,5,4,0,0,0,-.22f,
            .92f,.05f,.05f,18, .05f,.91f,.04f,12, .08f,.14f,.77f,18),
    VIVID("Chrome",0xff09b6b4,-19,-10,0,6,5,5,-3,-9,0,.45f,
            1.41f,-.05f,-.21f,-15, -.17f,1.19f,.11f,-11, -.18f,-.09f,1.28f,2),
    SNAP("Flash Snap",0xffc6a7ff,-22,27,6,-1,7,2,3,-30,3,.45f,
            1.19f,.04f,.02f,-27, .02f,1.19f,.02f,-28, .04f,.05f,1.11f,-10),

    LIGHTROOM("Daylight",0xffed9b44,6,-12,0,2,6,0,-9,-6,5,.08f,
            1.16f,-.02f,-.08f,5, -.04f,1.12f,-.04f,3, -.10f,.04f,.96f,12),
    AMBER("Amber 98",0xffe47138,8,-23,6,0,4,1,-12,-10,14,-.14f,
            .99f,.06f,-.07f,23, -.015f,.91f,.02f,15, .015f,.09f,.65f,21),
    GREEN("Quiet Green",0xff79af82,6,-14,-6,7,4,0,-6,-7,10,-.08f,
            .83f,.09f,.025f,5, .03f,.93f,-.03f,22, .015f,.19f,.65f,20),
    BLUE("Blue Hour",0xff7795fc,-13,-12,-5,7,17,11,-12,-16,9,.12f,
            1.22f,-.21f,.09f,-15, -.17f,1.03f,.15f,1, -.13f,.02f,1.04f,30),
    ROSE("Rose 160",0xffde8c83,16,-21,6,-2,3,5,-5,-5,8,-.12f,
            1.01f,.005f,-.035f,21, .055f,.83f,.025f,11, .10f,.045f,.73f,18),
    NOIR("Noir 400",0xffa3a2a2,-15,-22,0,0,0,0,0,-24,25,.50f,
            .284884f,.958368f,.096748f,-47.42f, .284884f,.958368f,.096748f,-47.42f,
            .284884f,.958368f,.096748f,-47.42f);

    final String label;
    final int swatch;
    final float shadows, highlights, shadowR, shadowG, shadowB, lightR, lightB, vignette, grain, detail;
    private final float[] rows;

    Look(String label,int swatch,float shadows,float highlights,float shadowR,float shadowG,
         float shadowB,float lightR,float lightB,float vignette,float grain,float detail,float... rows) {
        this.label = label;
        this.swatch = swatch;
        this.shadows = shadows;
        this.highlights = highlights;
        this.shadowR = shadowR;
        this.shadowG = shadowG;
        this.shadowB = shadowB;
        this.lightR = lightR;
        this.lightB = lightB;
        this.vignette = vignette;
        this.grain = grain;
        this.detail = detail;
        this.rows = rows;
    }

    boolean film() { return ordinal()>=LIGHTROOM.ordinal(); }

    float[] matrix(int percent) {
        if (this==CLEAN || percent<=0) return null;
        float t = Math.min(100,percent)/100f;
        float[] result = new float[20];
        for (int i=0; i<3; i++) {
            for (int j=0; j<3; j++) result[5*i+j] = t*rows[4*i+j]+(i==j ? 1-t : 0);
            result[5*i+4] = t*rows[4*i+3];
        }
        result[18] = 1;
        return result;
    }

    static float[] shaderRows(float[] matrix) {
        if (matrix == null) return CLEAN.rows.clone();
        float[] result = new float[12];
        for (int i=0; i<3; i++) {
            System.arraycopy(matrix,5*i,result,4*i,3);
            result[4*i+3] = matrix[5*i+4]/255f;
        }
        return result;
    }
}
