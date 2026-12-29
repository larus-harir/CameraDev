package dev.kcw.camera;

/** Rows are RGB coefficients plus a bias in 8-bit units, in display space. */
enum Look {
    CLEAN("원본", 1,0,0,0, 0,1,0,0, 0,0,1,0),
    DAY("햇살", 1.05f,.02f,-.03f,3, .01f,1.02f,-.02f,2, -.03f,.05f,.92f,2),
    AMBER("앰버", .97f,.08f,-.09f,12, .045f,.90f,.01f,6, .03f,.11f,.69f,14),
    BLUE("블루아워", .89f,.09f,-.06f,-4, .02f,.96f,.01f,0, -.06f,.13f,.97f,8),
    PORTRAIT("살구", .94f,.07f,-.025f,8, .04f,.90f,.025f,5, .04f,.04f,.85f,10),
    FOREST("숲", .99f,.02f,-.09f,-2, -.04f,1.12f,-.05f,0, -.02f,.10f,.88f,2),
    NOIR("누아르", .30f,.80f,.09f,-23, .30f,.80f,.09f,-23, .30f,.80f,.09f,-23);

    final String label;
    private final float[] rows;
    Look(String label, float... rows) {
        this.label = label;
        this.rows = rows;
    }

    // Snapshot at shutter time. The same coefficients feed GL and Android's ColorMatrix.
    float[] matrix(int percent) {
        if (this == CLEAN || percent <= 0) return null;
        float t = Math.min(100, percent) / 100f;
        float[] result = new float[20];
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 3; j++) {
                result[5*i+j] = rows[4*i+j] * t + (i == j ? 1-t : 0);
            }
            result[5*i+4] = rows[4*i+3] * t;
        }
        result[18] = 1;
        return result;
    }

    static float[] shaderRows(float[] matrix) {
        if (matrix == null) return CLEAN.rows;
        float[] result = new float[12];
        for (int i = 0; i < 3; i++) {
            System.arraycopy(matrix, 5*i, result, 4*i, 3);
            result[4*i+3] = matrix[5*i+4] / 255f;
        }
        return result;
    }
}
