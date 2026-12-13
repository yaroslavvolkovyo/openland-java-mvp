package openland;

/** Простой детерминированный value-noise для процедурной генерации мира. */
final class Noise {
    private Noise() {}

    static int hash(int x, int z, int seed) {
        int h = x * 374761393 + z * 668265263 + seed * 1442695041;
        h = (h ^ (h >>> 13)) * 1274126177;
        return h ^ (h >>> 16);
    }

    /** Число в диапазоне [0, 1) из хеша. */
    static float rand01(int h) {
        return (h >>> 8) / 16777216f;
    }

    static float value(float x, float z, int seed) {
        int xi = (int) Math.floor(x), zi = (int) Math.floor(z);
        float fx = x - xi, fz = z - zi;
        float u = fx * fx * (3 - 2 * fx), v = fz * fz * (3 - 2 * fz);
        float a = rand01(hash(xi, zi, seed));
        float b = rand01(hash(xi + 1, zi, seed));
        float c = rand01(hash(xi, zi + 1, seed));
        float d = rand01(hash(xi + 1, zi + 1, seed));
        float top = a + (b - a) * u;
        float bottom = c + (d - c) * u;
        return top + (bottom - top) * v;
    }

    /** Фрактальный шум, нормированный в [0, 1]. */
    static float fbm(float x, float z, int seed, int octaves) {
        float sum = 0, amp = 1, norm = 0, freq = 1;
        for (int i = 0; i < octaves; i++) {
            sum += value(x * freq, z * freq, seed + i * 101) * amp;
            norm += amp;
            amp *= 0.5f;
            freq *= 2f;
        }
        return sum / norm;
    }
}
