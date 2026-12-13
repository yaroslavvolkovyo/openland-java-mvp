package openland;

import java.util.Arrays;

/**
 * Минимальный программный 3D-рендерер: перспектива, z-буфер, плоское освещение,
 * туман по глубине, отсечение по ближней плоскости. Никаких внешних библиотек.
 */
final class Renderer {
    static final float NEAR = 0.1f;
    static final float AMBIENT = 0.50f;
    static final float DIFFUSE = 0.62f;

    static final int SKY_ZENITH = 0x3F80D8;
    static final int SKY_HORIZON = 0xC4DAF0;

    final int w, h;
    final int[] pixels;
    final float[] zbuf;

    // камера
    float camX, camY, camZ;
    private float rx, ry, rz, ux, uy, uz, fx, fy, fz;
    private float hfx, hfz, hrx, hrz;       // горизонтальные forward/right для быстрой отсечки
    private final float focal, scx, scy, tanHalfH;

    // туман
    float fogStart = 45f, fogEnd = 108f;
    private float fogInv;
    private final int fogR = (SKY_HORIZON >> 16) & 255, fogG = (SKY_HORIZON >> 8) & 255, fogB = SKY_HORIZON & 255;

    // солнце (нормализованное направление «на солнце»)
    private final float sunX, sunY, sunZ;

    // временные буферы
    private final float[] vx = new float[3], vy = new float[3], vz = new float[3];
    private final float[] px = new float[4], py = new float[4], pz = new float[4];
    private final float[] tu = new float[3], tv = new float[3], pu = new float[4], pv = new float[4];
    private final float[] cornerX = new float[8], cornerY = new float[8], cornerZ = new float[8];
    private final float[] primitiveScratch = new float[12];

    Renderer(int w, int h, int[] pixels, float vfovDeg) {
        this.w = w;
        this.h = h;
        this.pixels = pixels;
        this.zbuf = new float[w * h];
        this.focal = (h / 2f) / (float) Math.tan(Math.toRadians(vfovDeg) / 2.0);
        this.scx = w / 2f;
        this.scy = h / 2f;
        this.tanHalfH = (w / 2f) / focal;
        float sx = 0.5f, sy = 0.8f, sz = 0.35f;
        float l = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
        sunX = sx / l;
        sunY = sy / l;
        sunZ = sz / l;
    }

    void begin(float x, float y, float z, float yaw, float pitch) {
        camX = x;
        camY = y;
        camZ = z;
        float sy = (float) Math.sin(yaw), cy = (float) Math.cos(yaw);
        float sp = (float) Math.sin(pitch), cp = (float) Math.cos(pitch);
        fx = sy * cp; fy = sp; fz = cy * cp;
        rx = cy; ry = 0; rz = -sy;
        ux = -sy * sp; uy = cp; uz = -cy * sp;
        hfx = sy; hfz = cy; hrx = cy; hrz = -sy;
        fogInv = 1f / (fogEnd - fogStart);

        // небо: градиент по углу возвышения строки
        int zr = (SKY_ZENITH >> 16) & 255, zg = (SKY_ZENITH >> 8) & 255, zb = SKY_ZENITH & 255;
        for (int row = 0; row < h; row++) {
            float elev = pitch + (float) Math.atan((scy - (row + 0.5f)) / focal);
            float t = elev <= 0 ? 0f : Math.min(1f, (float) Math.pow(elev / 1.2f, 0.7));
            int r = (int) (fogR + (zr - fogR) * t);
            int g = (int) (fogG + (zg - fogG) * t);
            int b = (int) (fogB + (zb - fogB) * t);
            Arrays.fill(pixels, row * w, (row + 1) * w, (r << 16) | (g << 8) | b);
        }
        Arrays.fill(zbuf, 0f);
    }

    /** Грубая проверка видимости круга на плоскости XZ (по горизонтальному FOV). */
    boolean inView(float wx, float wz, float radius, float maxDist) {
        float dx = wx - camX, dz = wz - camZ;
        float d2 = dx * dx + dz * dz;
        float md = maxDist + radius;
        if (d2 > md * md) return false;
        float near = radius + 12f;
        if (d2 < near * near) return true;
        float fd = dx * hfx + dz * hfz;
        if (fd < -radius) return false;
        float lat = dx * hrx + dz * hrz;
        return Math.abs(lat) <= (fd + radius) * tanHalfH * 1.15f + radius;
    }

    // ---------------------------------------------------------------- геометрия

    /**
     * Треугольник в мировых координатах. (hx,hy,hz) — подсказка направления внешней нормали:
     * порядок вершин подгоняется под неё автоматически. Нулевая подсказка — порядок как есть.
     */
    void tri(float x0, float y0, float z0, float x1, float y1, float z1, float x2, float y2, float z2,
             int rgb, float hx, float hy, float hz, boolean twoSided) {
        triInternal(x0, y0, z0, x1, y1, z1, x2, y2, z2, rgb, hx, hy, hz,
                twoSided, null, 0, 0, 0, 0, 0, 0);
    }

    void triTextured(float x0, float y0, float z0, float x1, float y1, float z1, float x2, float y2, float z2,
                     int rgb, float u0, float v0, float u1, float v1, float u2, float v2,
                     MeshModel.Texture texture, boolean twoSided) {
        triInternal(x0, y0, z0, x1, y1, z1, x2, y2, z2, rgb, 0, 0, 0,
                twoSided, texture, u0, v0, u1, v1, u2, v2);
    }

    private void triInternal(float x0, float y0, float z0, float x1, float y1, float z1, float x2, float y2, float z2,
                             int rgb, float hx, float hy, float hz, boolean twoSided,
                             MeshModel.Texture texture, float u0, float v0, float u1, float v1, float u2, float v2) {
        float e1x = x1 - x0, e1y = y1 - y0, e1z = z1 - z0;
        float e2x = x2 - x0, e2y = y2 - y0, e2z = z2 - z0;
        float nx = e1y * e2z - e1z * e2y, ny = e1z * e2x - e1x * e2z, nz = e1x * e2y - e1y * e2x;
        if (hx != 0 || hy != 0 || hz != 0) {
            if (nx * hx + ny * hy + nz * hz < 0) {
                float t;
                t = x1; x1 = x2; x2 = t;
                t = y1; y1 = y2; y2 = t;
                t = z1; z1 = z2; z2 = t;
                t = u1; u1 = u2; u2 = t;
                t = v1; v1 = v2; v2 = t;
                nx = -nx; ny = -ny; nz = -nz;
            }
        }
        float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (len < 1e-12f) return;
        float il = 1f / len;
        nx *= il; ny *= il; nz *= il;

        float facing = nx * (camX - x0) + ny * (camY - y0) + nz * (camZ - z0);
        if (facing < 0) {
            if (!twoSided) return;
            nx = -nx; ny = -ny; nz = -nz;
        }
        float light = AMBIENT + DIFFUSE * Math.max(0f, nx * sunX + ny * sunY + nz * sunZ);
        int cr = Math.min(255, (int) (((rgb >> 16) & 255) * light));
        int cg = Math.min(255, (int) (((rgb >> 8) & 255) * light));
        int cb = Math.min(255, (int) ((rgb & 255) * light));

        // в пространство камеры
        float dx = x0 - camX, dy = y0 - camY, dz = z0 - camZ;
        vx[0] = dx * rx + dy * ry + dz * rz; vy[0] = dx * ux + dy * uy + dz * uz; vz[0] = dx * fx + dy * fy + dz * fz;
        dx = x1 - camX; dy = y1 - camY; dz = z1 - camZ;
        vx[1] = dx * rx + dy * ry + dz * rz; vy[1] = dx * ux + dy * uy + dz * uz; vz[1] = dx * fx + dy * fy + dz * fz;
        dx = x2 - camX; dy = y2 - camY; dz = z2 - camZ;
        vx[2] = dx * rx + dy * ry + dz * rz; vy[2] = dx * ux + dy * uy + dz * uz; vz[2] = dx * fx + dy * fy + dz * fz;
        tu[0] = u0; tv[0] = v0;
        tu[1] = u1; tv[1] = v1;
        tu[2] = u2; tv[2] = v2;

        if (vz[0] < NEAR && vz[1] < NEAR && vz[2] < NEAR) return;

        int n = 0;
        for (int i = 0; i < 3; i++) {
            int j = (i + 1) % 3;
            boolean ain = vz[i] >= NEAR, bin = vz[j] >= NEAR;
            if (ain) {
                px[n] = vx[i]; py[n] = vy[i]; pz[n] = vz[i];
                pu[n] = tu[i]; pv[n] = tv[i];
                n++;
            }
            if (ain != bin) {
                float t = (NEAR - vz[i]) / (vz[j] - vz[i]);
                px[n] = vx[i] + (vx[j] - vx[i]) * t;
                py[n] = vy[i] + (vy[j] - vy[i]) * t;
                pz[n] = NEAR;
                pu[n] = tu[i] + (tu[j] - tu[i]) * t;
                pv[n] = tv[i] + (tv[j] - tv[i]) * t;
                n++;
            }
        }
        if (n < 3) return;

        float sx0 = scx + focal * px[0] / pz[0], sy0 = scy - focal * py[0] / pz[0], iz0 = 1f / pz[0];
        for (int i = 1; i + 1 < n; i++) {
            float sx1 = scx + focal * px[i] / pz[i], sy1 = scy - focal * py[i] / pz[i], iz1 = 1f / pz[i];
            float sx2 = scx + focal * px[i + 1] / pz[i + 1], sy2 = scy - focal * py[i + 1] / pz[i + 1], iz2 = 1f / pz[i + 1];
            if (texture == null) {
                raster(sx0, sy0, iz0, sx1, sy1, iz1, sx2, sy2, iz2, cr, cg, cb);
            } else {
                rasterTextured(sx0, sy0, iz0, pu[0], pv[0],
                        sx1, sy1, iz1, pu[i], pv[i],
                        sx2, sy2, iz2, pu[i + 1], pv[i + 1],
                        cr, cg, cb, texture);
            }
        }
    }

    private void raster(float x0, float y0, float z0, float x1, float y1, float z1,
                        float x2, float y2, float z2, int cr, int cg, int cb) {
        int minX = (int) Math.floor(Math.min(x0, Math.min(x1, x2)));
        int maxX = (int) Math.ceil(Math.max(x0, Math.max(x1, x2)));
        int minY = (int) Math.floor(Math.min(y0, Math.min(y1, y2)));
        int maxY = (int) Math.ceil(Math.max(y0, Math.max(y1, y2)));
        if (minX < 0) minX = 0;
        if (minY < 0) minY = 0;
        if (maxX > w - 1) maxX = w - 1;
        if (maxY > h - 1) maxY = h - 1;
        if (minX > maxX || minY > maxY) return;

        float area = (x1 - x0) * (y2 - y0) - (x2 - x0) * (y1 - y0);
        if (area > -1e-4f && area < 1e-4f) return;
        float inv = 1f / area;
        float a0 = (x1 * y2 - x2 * y1) * inv, b0 = (y1 - y2) * inv, c0 = (x2 - x1) * inv;
        float a1 = (x2 * y0 - x0 * y2) * inv, b1 = (y2 - y0) * inv, c1 = (x0 - x2) * inv;
        float dz0 = z0 - z2, dz1 = z1 - z2;
        final float eps = -1e-4f;   // небольшой допуск, чтобы не было дырок на стыках
        final int color = (cr << 16) | (cg << 8) | cb;

        for (int y = minY; y <= maxY; y++) {
            float pyc = y + 0.5f;
            float pxc = minX + 0.5f;
            float w0 = a0 + b0 * pxc + c0 * pyc;
            float w1 = a1 + b1 * pxc + c1 * pyc;
            int idx = y * w + minX;
            for (int x = minX; x <= maxX; x++, idx++, w0 += b0, w1 += b1) {
                float w2 = 1f - w0 - w1;
                if (w0 < eps || w1 < eps || w2 < eps) continue;
                float iz = z2 + w0 * dz0 + w1 * dz1;
                if (iz > zbuf[idx]) {
                    zbuf[idx] = iz;
                    float z = 1f / iz;
                    if (z > fogStart) {
                        float t = (z - fogStart) * fogInv;
                        if (t > 1f) t = 1f;
                        int ti = (int) (t * 256f), si = 256 - ti;
                        pixels[idx] = (((cr * si + fogR * ti) >> 8) << 16)
                                | (((cg * si + fogG * ti) >> 8) << 8)
                                | ((cb * si + fogB * ti) >> 8);
                    } else {
                        pixels[idx] = color;
                    }
                }
            }
        }
    }

    private void rasterTextured(float x0, float y0, float z0, float u0, float v0,
                                float x1, float y1, float z1, float u1, float v1,
                                float x2, float y2, float z2, float u2, float v2,
                                int cr, int cg, int cb, MeshModel.Texture texture) {
        int minX = Math.max(0, (int) Math.floor(Math.min(x0, Math.min(x1, x2))));
        int maxX = Math.min(w - 1, (int) Math.ceil(Math.max(x0, Math.max(x1, x2))));
        int minY = Math.max(0, (int) Math.floor(Math.min(y0, Math.min(y1, y2))));
        int maxY = Math.min(h - 1, (int) Math.ceil(Math.max(y0, Math.max(y1, y2))));
        if (minX > maxX || minY > maxY) return;

        float area = (x1 - x0) * (y2 - y0) - (x2 - x0) * (y1 - y0);
        if (area > -1e-4f && area < 1e-4f) return;
        float inv = 1f / area;
        float a0 = (x1 * y2 - x2 * y1) * inv, b0 = (y1 - y2) * inv, c0 = (x2 - x1) * inv;
        float a1 = (x2 * y0 - x0 * y2) * inv, b1 = (y2 - y0) * inv, c1 = (x0 - x2) * inv;
        float dz0 = z0 - z2, dz1 = z1 - z2;
        float du0 = u0 * z0 - u2 * z2, du1 = u1 * z1 - u2 * z2;
        float dv0 = v0 * z0 - v2 * z2, dv1 = v1 * z1 - v2 * z2;
        final float eps = -1e-4f;
        for (int y = minY; y <= maxY; y++) {
            float pyc = y + 0.5f;
            float pxc = minX + 0.5f;
            float w0 = a0 + b0 * pxc + c0 * pyc;
            float w1 = a1 + b1 * pxc + c1 * pyc;
            int idx = y * w + minX;
            for (int x = minX; x <= maxX; x++, idx++, w0 += b0, w1 += b1) {
                float w2 = 1f - w0 - w1;
                if (w0 < eps || w1 < eps || w2 < eps) continue;
                float iz = z2 + w0 * dz0 + w1 * dz1;
                if (iz > zbuf[idx]) {
                    float u = (u2 * z2 + w0 * du0 + w1 * du1) / iz;
                    float v = (v2 * z2 + w0 * dv0 + w1 * dv1) / iz;
                    int texel = texture.sample(u, v);
                    int red = (((texel >> 16) & 255) * cr) >> 8;
                    int green = (((texel >> 8) & 255) * cg) >> 8;
                    int blue = ((texel & 255) * cb) >> 8;
                    float depth = 1f / iz;
                    zbuf[idx] = iz;
                    if (depth > fogStart) {
                        float t = Math.min(1f, (depth - fogStart) * fogInv);
                        int ti = (int) (t * 256f), si = 256 - ti;
                        pixels[idx] = (((red * si + fogR * ti) >> 8) << 16)
                                | (((green * si + fogG * ti) >> 8) << 8)
                                | ((blue * si + fogB * ti) >> 8);
                    } else {
                        pixels[idx] = (red << 16) | (green << 8) | blue;
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------- примитивы

    /**
     * Параллелепипед: центр = (px,py,pz) + R·(lx,ly,lz), полуразмеры (hx,hy,hz) по локальным осям.
     * R — матрица поворота модели (Mat.IDENTITY для осевого).
     */
    void box(float[] R, float pxw, float pyw, float pzw, float lx, float ly, float lz,
             float hx, float hy, float hz, int rgb) {
        float cxw = pxw + R[0] * lx + R[1] * ly + R[2] * lz;
        float cyw = pyw + R[3] * lx + R[4] * ly + R[5] * lz;
        float czw = pzw + R[6] * lx + R[7] * ly + R[8] * lz;
        for (int i = 0; i < 8; i++) {
            float sx = (i & 1) != 0 ? hx : -hx;
            float sy = (i & 2) != 0 ? hy : -hy;
            float sz = (i & 4) != 0 ? hz : -hz;
            cornerX[i] = cxw + R[0] * sx + R[1] * sy + R[2] * sz;
            cornerY[i] = cyw + R[3] * sx + R[4] * sy + R[5] * sz;
            cornerZ[i] = czw + R[6] * sx + R[7] * sy + R[8] * sz;
        }
        face(R, 1, 0, 0, 1, 3, 7, 5, rgb);
        face(R, -1, 0, 0, 0, 2, 6, 4, rgb);
        face(R, 0, 1, 0, 2, 3, 7, 6, rgb);
        face(R, 0, -1, 0, 0, 1, 5, 4, rgb);
        face(R, 0, 0, 1, 4, 5, 7, 6, rgb);
        face(R, 0, 0, -1, 0, 1, 3, 2, rgb);
    }

    private void face(float[] R, float nx, float ny, float nz, int a, int b, int c, int d, int rgb) {
        float wnx = R[0] * nx + R[1] * ny + R[2] * nz;
        float wny = R[3] * nx + R[4] * ny + R[5] * nz;
        float wnz = R[6] * nx + R[7] * ny + R[8] * nz;
        tri(cornerX[a], cornerY[a], cornerZ[a], cornerX[b], cornerY[b], cornerZ[b], cornerX[c], cornerY[c], cornerZ[c],
                rgb, wnx, wny, wnz, false);
        tri(cornerX[a], cornerY[a], cornerZ[a], cornerX[c], cornerY[c], cornerZ[c], cornerX[d], cornerY[d], cornerZ[d],
                rgb, wnx, wny, wnz, false);
    }

    /** Четырёхсторонняя пирамида с квадратным основанием (для крон деревьев). */
    void pyramid(float cx, float baseY, float cz, float half, float height, int rgb) {
        float ax = cx, ay = baseY + height, az = cz;
        float x0 = cx - half, x1 = cx + half, z0 = cz - half, z1 = cz + half;
        tri(ax, ay, az, x0, baseY, z0, x1, baseY, z0, rgb, 0, 0.5f, -1, false);
        tri(ax, ay, az, x1, baseY, z0, x1, baseY, z1, rgb, 1, 0.5f, 0, false);
        tri(ax, ay, az, x1, baseY, z1, x0, baseY, z1, rgb, 0, 0.5f, 1, false);
        tri(ax, ay, az, x0, baseY, z1, x0, baseY, z0, rgb, -1, 0.5f, 0, false);
    }

    void cone(float cx, float baseY, float cz, float radius, float height, int rgb, int sides) {
        float apexY = baseY + height;
        for (int i = 0; i < sides; i++) {
            float a = (float) (i * Math.PI * 2.0 / sides);
            float b = (float) ((i + 1) * Math.PI * 2.0 / sides);
            float ax = cx + (float) Math.cos(a) * radius, az = cz + (float) Math.sin(a) * radius;
            float bx = cx + (float) Math.cos(b) * radius, bz = cz + (float) Math.sin(b) * radius;
            float mid = (a + b) * 0.5f;
            tri(cx, apexY, cz, ax, baseY, az, bx, baseY, bz, rgb,
                    (float) Math.cos(mid), radius / height, (float) Math.sin(mid), false);
        }
    }

    void ellipsoid(float cx, float cy, float cz, float rx, float ry, float rz, int rgb, int slices, int stacks) {
        for (int stack = 0; stack < stacks; stack++) {
            float lat0 = (float) (-Math.PI / 2.0 + Math.PI * stack / stacks);
            float lat1 = (float) (-Math.PI / 2.0 + Math.PI * (stack + 1) / stacks);
            for (int slice = 0; slice < slices; slice++) {
                float lon0 = (float) (Math.PI * 2.0 * slice / slices);
                float lon1 = (float) (Math.PI * 2.0 * (slice + 1) / slices);
                ellipsoidPoint(cx, cy, cz, rx, ry, rz, lat0, lon0, 0);
                ellipsoidPoint(cx, cy, cz, rx, ry, rz, lat0, lon1, 3);
                ellipsoidPoint(cx, cy, cz, rx, ry, rz, lat1, lon1, 6);
                ellipsoidPoint(cx, cy, cz, rx, ry, rz, lat1, lon0, 9);
                float nx = 0, ny = 0, nz = 0;
                for (int vertex = 0; vertex < 4; vertex++) {
                    nx += (primitiveScratch[vertex * 3] - cx) / rx;
                    ny += (primitiveScratch[vertex * 3 + 1] - cy) / ry;
                    nz += (primitiveScratch[vertex * 3 + 2] - cz) / rz;
                }
                tri(primitiveScratch[0], primitiveScratch[1], primitiveScratch[2],
                        primitiveScratch[3], primitiveScratch[4], primitiveScratch[5],
                        primitiveScratch[6], primitiveScratch[7], primitiveScratch[8], rgb, nx, ny, nz, false);
                tri(primitiveScratch[0], primitiveScratch[1], primitiveScratch[2],
                        primitiveScratch[6], primitiveScratch[7], primitiveScratch[8],
                        primitiveScratch[9], primitiveScratch[10], primitiveScratch[11], rgb, nx, ny, nz, false);
            }
        }
    }

    private void ellipsoidPoint(float cx, float cy, float cz, float rx, float ry, float rz,
                                float latitude, float longitude, int offset) {
        float ring = (float) Math.cos(latitude);
        primitiveScratch[offset] = cx + rx * ring * (float) Math.cos(longitude);
        primitiveScratch[offset + 1] = cy + ry * (float) Math.sin(latitude);
        primitiveScratch[offset + 2] = cz + rz * ring * (float) Math.sin(longitude);
    }

    void torusY(float cx, float cy, float cz, float radius, float tube, int around, int across, int rgb) {
        for (int i = 0; i < around; i++) {
            float a0 = (float) (Math.PI * 2.0 * i / around);
            float a1 = (float) (Math.PI * 2.0 * (i + 1) / around);
            for (int j = 0; j < across; j++) {
                float b0 = (float) (Math.PI * 2.0 * j / across);
                float b1 = (float) (Math.PI * 2.0 * (j + 1) / across);
                torusPoint(cx, cy, cz, radius, tube, a0, b0, 0);
                torusPoint(cx, cy, cz, radius, tube, a1, b0, 3);
                torusPoint(cx, cy, cz, radius, tube, a1, b1, 6);
                torusPoint(cx, cy, cz, radius, tube, a0, b1, 9);
                float a = (a0 + a1) * 0.5f, b = (b0 + b1) * 0.5f;
                float nx = (float) Math.cos(b) * (float) Math.cos(a);
                float ny = (float) Math.sin(b);
                float nz = (float) Math.cos(b) * (float) Math.sin(a);
                tri(primitiveScratch[0], primitiveScratch[1], primitiveScratch[2],
                        primitiveScratch[3], primitiveScratch[4], primitiveScratch[5],
                        primitiveScratch[6], primitiveScratch[7], primitiveScratch[8],
                        rgb, nx, ny, nz, false);
                tri(primitiveScratch[0], primitiveScratch[1], primitiveScratch[2],
                        primitiveScratch[6], primitiveScratch[7], primitiveScratch[8],
                        primitiveScratch[9], primitiveScratch[10], primitiveScratch[11],
                        rgb, nx, ny, nz, false);
            }
        }
    }

    private void torusPoint(float cx, float cy, float cz, float radius, float tube,
                            float around, float across, int offset) {
        float ring = radius + tube * (float) Math.cos(across);
        primitiveScratch[offset] = cx + ring * (float) Math.cos(around);
        primitiveScratch[offset + 1] = cy + tube * (float) Math.sin(across);
        primitiveScratch[offset + 2] = cz + ring * (float) Math.sin(around);
    }

    void cylinderX(float[] R, float cx, float cy, float cz, float halfWidth, float radius, int sides, int rgb) {
        float nx = R[0], ny = R[3], nz = R[6];
        for (int i = 0; i < sides; i++) {
            float a = (float) (i * Math.PI * 2.0 / sides);
            float b = (float) ((i + 1) * Math.PI * 2.0 / sides);
            float ca = (float) Math.cos(a), sa = (float) Math.sin(a);
            float cb = (float) Math.cos(b), sb = (float) Math.sin(b);

            modelPoint(R, cx, cy, cz, -halfWidth, radius * ca, radius * sa, 0);
            modelPoint(R, cx, cy, cz, halfWidth, radius * ca, radius * sa, 3);
            modelPoint(R, cx, cy, cz, halfWidth, radius * cb, radius * sb, 6);
            modelPoint(R, cx, cy, cz, -halfWidth, radius * cb, radius * sb, 9);
            float mid = (a + b) * 0.5f;
            float radialY = (float) Math.cos(mid), radialZ = (float) Math.sin(mid);
            float shellNx = R[1] * radialY + R[2] * radialZ;
            float shellNy = R[4] * radialY + R[5] * radialZ;
            float shellNz = R[7] * radialY + R[8] * radialZ;
            tri(primitiveScratch[0], primitiveScratch[1], primitiveScratch[2],
                    primitiveScratch[3], primitiveScratch[4], primitiveScratch[5],
                    primitiveScratch[6], primitiveScratch[7], primitiveScratch[8],
                    rgb, shellNx, shellNy, shellNz, false);
            tri(primitiveScratch[0], primitiveScratch[1], primitiveScratch[2],
                    primitiveScratch[6], primitiveScratch[7], primitiveScratch[8],
                    primitiveScratch[9], primitiveScratch[10], primitiveScratch[11],
                    rgb, shellNx, shellNy, shellNz, false);

            modelPoint(R, cx, cy, cz, halfWidth, 0, 0, 0);
            modelPoint(R, cx, cy, cz, halfWidth, radius * ca, radius * sa, 3);
            modelPoint(R, cx, cy, cz, halfWidth, radius * cb, radius * sb, 6);
            tri(primitiveScratch[0], primitiveScratch[1], primitiveScratch[2],
                    primitiveScratch[3], primitiveScratch[4], primitiveScratch[5],
                    primitiveScratch[6], primitiveScratch[7], primitiveScratch[8],
                    rgb, nx, ny, nz, false);

            modelPoint(R, cx, cy, cz, -halfWidth, 0, 0, 0);
            modelPoint(R, cx, cy, cz, -halfWidth, radius * ca, radius * sa, 3);
            modelPoint(R, cx, cy, cz, -halfWidth, radius * cb, radius * sb, 6);
            tri(primitiveScratch[0], primitiveScratch[1], primitiveScratch[2],
                    primitiveScratch[3], primitiveScratch[4], primitiveScratch[5],
                    primitiveScratch[6], primitiveScratch[7], primitiveScratch[8],
                    rgb, -nx, -ny, -nz, false);
        }
    }

    private void modelPoint(float[] R, float cx, float cy, float cz,
                            float lx, float ly, float lz, int offset) {
        primitiveScratch[offset] = cx + R[0] * lx + R[1] * ly + R[2] * lz;
        primitiveScratch[offset + 1] = cy + R[3] * lx + R[4] * ly + R[5] * lz;
        primitiveScratch[offset + 2] = cz + R[6] * lx + R[7] * ly + R[8] * lz;
    }
}
