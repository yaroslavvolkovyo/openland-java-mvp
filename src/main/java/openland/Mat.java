package openland;

/** Маленькие 3x3 матрицы (row-major) для поворота моделей. */
final class Mat {
    private Mat() {}

    static final float[] IDENTITY = {1, 0, 0, 0, 1, 0, 0, 0, 1};

    static void mul(float[] a, float[] b, float[] o) {
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 3; j++) {
                o[i * 3 + j] = a[i * 3] * b[j] + a[i * 3 + 1] * b[3 + j] + a[i * 3 + 2] * b[6 + j];
            }
        }
    }

    /**
     * Локальные оси: +z — вперёд, +x — вправо, +y — вверх.
     * yaw=0 смотрит в +z. Положительный pitch — нос вверх, положительный roll — правая сторона вверх.
     */
    static void rot(float yaw, float pitch, float roll, float[] out) {
        float cy = (float) Math.cos(yaw), sy = (float) Math.sin(yaw);
        float cp = (float) Math.cos(pitch), sp = (float) Math.sin(pitch);
        float cr = (float) Math.cos(roll), sr = (float) Math.sin(roll);
        float[] ry = {cy, 0, sy, 0, 1, 0, -sy, 0, cy};
        float[] rx = {1, 0, 0, 0, cp, sp, 0, -sp, cp};
        float[] rz = {cr, -sr, 0, sr, cr, 0, 0, 0, 1};
        float[] tmp = new float[9];
        mul(ry, rx, tmp);
        mul(tmp, rz, out);
    }

    static void rotYaw(float yaw, float[] out) {
        float c = (float) Math.cos(yaw), s = (float) Math.sin(yaw);
        out[0] = c; out[1] = 0; out[2] = s;
        out[3] = 0; out[4] = 1; out[5] = 0;
        out[6] = -s; out[7] = 0; out[8] = c;
    }
}
