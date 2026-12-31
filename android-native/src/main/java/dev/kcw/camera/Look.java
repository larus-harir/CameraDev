package dev.kcw.camera;

/**
 * Independent sRGB renderings. Camera and stock names describe visual references,
 * not manufacturer's transforms. The mixer also supplies the video / legacy look.
 * Tone, hue sectors, detail and grain are shared between Recipe and LiveTone.
 */
enum Look {
    CLEAN("원본",0xffc9c6bd,
            new Tone(0,0,0,0,0,0,0),new Hue(0,0,0,0),new Texture(0,0,0,0),
            1,0,0,0, 0,1,0,0, 0,0,1,0),

    // ILCE-7M4 FL: crisp luminance separation, calmer chroma, blue-green depth.
    SONY("Sony Style",0xff85abb7,
            new Tone(-34,13,-7,4,8,1,-5),new Hue(-.05f,.08f,.16f,.14f),
            new Texture(.24f,-4,0,0),
            .90f,.21f,-.07f,-7, .07f,.92f,.08f,-7, .055f,.16f,.86f,-6),
    // R6 II Portrait: lift warm midtones toward rose without lifting blues too.
    CANON("Canon Style",0xffeaa09a,
            new Tone(23,-12,3,0,3,6,-1),new Hue(.24f,-.09f,-.08f,-.04f),
            new Texture(-.20f,0,0,0),
            1.04f,-.03f,-.04f,14, .01f,.94f,.005f,10, .03f,.03f,.88f,13),
    // Z 8 Landscape: strong local separation, saturated foliage and deep skies.
    NIKON("Nikon Style",0xffefc541,
            new Tone(-17,8,2,1,0,4,-6),new Hue(.03f,.28f,.24f,-.08f),
            new Texture(.51f,-3,0,0),
            1.26f,-.09f,-.09f,-9, -.10f,1.23f,-.055f,-8, -.09f,-.13f,1.28f,-7),

    GOLD("Gold 200",0xffe5a538,
            new Tone(9,-29,8,3,1,10,-15),new Hue(.08f,-.16f,-.12f,.11f),
            new Texture(.02f,-9,14,.95f),
            1.07f,.05f,-.10f,13, -.012f,.98f,.00f,14, -.06f,.12f,.78f,16),
    ULTRA("UltraMax 400",0xffed6436,
            new Tone(-16,-5,11,6,5,10,-10),new Hue(.04f,.12f,.23f,.16f),
            new Texture(.17f,-10,20,1.35f),
            1.29f,-.09f,-.12f,-2, -.085f,1.21f,-.10f,-2, -.09f,-.12f,1.20f,4),
    PORTRA("Portra 400",0xffdfa6a3,
            new Tone(15,-31,5,3,5,4,-4),new Hue(.11f,-.10f,-.02f,.08f),
            new Texture(-.09f,-5,9,.74f),
            .95f,.045f,-.09f,24, .035f,.84f,.02f,20, .025f,.105f,.72f,22),
    // 5219: a tungsten-biased scan, not a second automatic white balance.
    VISION("500T",0xff568fad,
            new Tone(-12,-29,-4,5,13,15,-14),new Hue(.20f,-.10f,.13f,.32f),
            new Texture(.06f,-13,15,1.12f),
            1.17f,-.16f,.035f,-5, -.08f,1.03f,.07f,4, -.105f,.04f,1.025f,21),
    FUJI("Superia 400",0xff6bb982,
            new Tone(-4,-10,-4,6,3,5,2),new Hue(.09f,.21f,-.02f,.25f),
            new Texture(.11f,-8,18,1.24f),
            1.02f,-.12f,.03f,12, -.035f,1.05f,-.08f,19, -.015f,.09f,.845f,17),
    // Medium-contrast HP5 Plus at box speed. Neutral channel equality is retained
    // through the entire pass, including the luminance-only grain.
    HP5("HP5 Plus",0xffa9aba6,
            new Tone(-13,-3,0,0,0,0,0),new Hue(0,0,0,0),
            new Texture(.32f,-13,25,1.60f),
            .305f,.665f,.09f,-7, .305f,.665f,.09f,-7, .305f,.665f,.09f,-7);

    // Curve and shadow/highlight offsets use 8-bit code values.
    record Tone(float low,float high,float shadowR,float shadowG,float shadowB,float lightR,float lightB) {}
    record Hue(float orange,float leaf,float blue,float aqua) {}
    record Texture(float detail,float vignette,float grain,float scale) {}

    final String label;
    final int swatch;
    final Tone tone;
    final Hue hue;
    final float detail,vignette,grain,scale;
    private final float[] rows;

    Look(String label,int swatch,Tone tone,Hue hue,Texture texture,float... rows) {
        this.label=label;
        this.swatch=swatch;
        this.tone=tone;
        this.hue=hue;
        this.detail=texture.detail();
        this.vignette=texture.vignette();
        this.grain=texture.grain();
        this.scale=texture.scale();
        this.rows=rows;
    }

    boolean film() { return ordinal()>=GOLD.ordinal(); }

    /** 1.2 and 1.3 saved enum keys, including the retired flash-inspired grade. */
    static Look restore(String key, boolean film) {
        Look fallback = film ? ULTRA : SONY;
        if (key==null) return fallback;
        Look choice = switch (key) {
            case "CRISP", "SNAP" -> SONY;
            case "PORTRAIT" -> CANON;
            case "VIVID" -> NIKON;
            case "AMBER" -> GOLD;
            case "LIGHTROOM" -> ULTRA;
            case "ROSE" -> PORTRA;
            case "BLUE" -> VISION;
            case "GREEN" -> FUJI;
            case "NOIR" -> HP5;
            default -> {
                try { yield valueOf(key); }
                catch (IllegalArgumentException badKey) { yield fallback; }
            }
        };
        return choice==CLEAN || choice.film()==film ? choice : fallback;
    }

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
