package openland;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Random;

/**
 * Бесконечный процедурный мир: рельеф, деревья и предметы генерируются по чанкам.
 * Высота считается в узлах сетки, между узлами — линейная интерполяция по треугольникам,
 * поэтому физика совпадает с тем, что рисует рендерер.
 */
final class World {
    static final float CELL = 4f / 3f;
    static final int CHUNK_CELLS = 48;
    static final float CHUNK_SIZE = CELL * CHUNK_CELLS;
    static final int V = CHUNK_CELLS + 1;
    static final float WATER = 0f;
    static final float SHOP_X = 22f;
    static final float SHOP_Z = 11f;

    private static final float[][][] ROADS = {
            {{-260, 48}, {-200, 36}, {-140, 22}, {-80, 6}, {-30, -2}, {0, 0},
                    {40, 4}, {95, 20}, {150, 34}, {210, 25}, {270, 5}},
            {{40, 4}, {48, -16}, {68, -34}, {96, -42}, {122, -30}},
            {{40, 4}, {56, 23}, {78, 49}, {112, 64}, {145, 57}}
    };

    static final class Tree {
        final float x, y, z, scale;
        final int kind;

        Tree(float x, float y, float z, float scale, int kind) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.scale = scale;
            this.kind = kind;
        }

        float trunkRadius() {
            return 0.35f * scale;
        }
    }

    static final class Grass {
        final float x, y, z, scale;
        final int color, flowerColor;

        Grass(float x, float y, float z, float scale, int color, int flowerColor) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.scale = scale;
            this.color = color;
            this.flowerColor = flowerColor;
        }
    }

    static final class MudPatch {
        final float x, y, z, radius;

        MudPatch(float x, float y, float z, float radius) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.radius = radius;
        }
    }

    static final class Rock {
        final float x, y, z, scale, rotation;
        final int color;

        Rock(float x, float y, float z, float scale, float rotation, int color) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.scale = scale;
            this.rotation = rotation;
            this.color = color;
        }

        float radius() {
            return scale * 0.6f;
        }
    }

    static final class Chunk {
        final int cx, cz;
        final float[] h = new float[V * V];
        final ArrayList<Tree> trees = new ArrayList<>();
        final ArrayList<Grass> grass = new ArrayList<>();
        final ArrayList<MudPatch> mud = new ArrayList<>();
        final ArrayList<Rock> rocks = new ArrayList<>();
        final ArrayList<WorldItem> items = new ArrayList<>();
        final ArrayList<Zombie> zombies = new ArrayList<>();

        Chunk(int cx, int cz) {
            this.cx = cx;
            this.cz = cz;
        }
    }

    final int seed;
    private final HashMap<Long, Chunk> chunks = new HashMap<>();

    World(int seed) {
        this.seed = seed;
    }

    static int roadRouteCount() {
        return ROADS.length;
    }

    static int roadPointCount(int route) {
        return ROADS[route].length;
    }

    static float roadPointX(int route, int point) {
        return ROADS[route][point][0];
    }

    static float roadPointZ(int route, int point) {
        return ROADS[route][point][1];
    }

    static boolean nearRoad(float x, float z, float radius) {
        float radiusSq = radius * radius;
        for (float[][] route : ROADS) {
            for (int i = 0; i + 1 < route.length; i++) {
                float ax = route[i][0], az = route[i][1];
                float dx = route[i + 1][0] - ax, dz = route[i + 1][1] - az;
                float lengthSq = dx * dx + dz * dz;
                float t = lengthSq == 0 ? 0 : ((x - ax) * dx + (z - az) * dz) / lengthSq;
                t = Math.max(0f, Math.min(1f, t));
                float ox = x - (ax + dx * t), oz = z - (az + dz * t);
                if (ox * ox + oz * oz <= radiusSq) return true;
            }
        }
        return false;
    }

    boolean hitsShop(float x, float z, float radius) {
        return Math.abs(x - SHOP_X) < 4f + radius && Math.abs(z - SHOP_Z) < 3f + radius;
    }

    private static long key(int cx, int cz) {
        return ((long) cx << 32) ^ (cz & 0xffffffffL);
    }

    static int chunkOf(float v) {
        return (int) Math.floor(v / CHUNK_SIZE);
    }

    boolean isForest(float x, float z) {
        int cx = chunkOf(x), cz = chunkOf(z);
        return forestDensity(cx, cz) > 0.4f;
    }

    private float forestDensity(int cx, int cz) {
        float x = (cx + 0.5f) * CHUNK_SIZE, z = (cz + 0.5f) * CHUNK_SIZE;
        return Noise.fbm(x * 0.012f, z * 0.012f, seed + 3, 2);
    }

    Chunk chunk(int cx, int cz) {
        long k = key(cx, cz);
        Chunk c = chunks.get(k);
        if (c == null) {
            c = new Chunk(cx, cz);
            for (int lz = 0; lz < V; lz++) {
                for (int lx = 0; lx < V; lx++) {
                    float x = (cx * CHUNK_CELLS + lx) * CELL;
                    float z = (cz * CHUNK_CELLS + lz) * CELL;
                    c.h[lz * V + lx] = generateHeight(x, z);
                }
            }
            chunks.put(k, c);   // сначала кладём в кэш — populate() использует groundHeight()
            populate(c);
        }
        return c;
    }

    private float generateHeight(float x, float z) {
        float n = Noise.fbm(x * 0.006f, z * 0.006f, seed, 4);
        float h = (n - 0.5f) * 34f + 3.5f;
        float m = Noise.fbm(x * 0.002f + 100f, z * 0.002f - 50f, seed + 9, 3);
        h += Math.max(0f, m - 0.58f) * 90f;
        // ровная поляна вокруг точки старта
        float d = (float) Math.sqrt(x * x + z * z);
        float t = Math.min(1f, Math.max(0f, (d - 28f) / 60f));
        t = t * t * (3 - 2 * t);
        return 2f + (h - 2f) * t;
    }

    private float vertexHeight(int ix, int iz) {
        int cx = Math.floorDiv(ix, CHUNK_CELLS), cz = Math.floorDiv(iz, CHUNK_CELLS);
        int lx = Math.floorMod(ix, CHUNK_CELLS), lz = Math.floorMod(iz, CHUNK_CELLS);
        Chunk c = chunks.get(key(cx, cz));
        if (c != null) return c.h[lz * V + lx];
        return generateHeight(ix * CELL, iz * CELL);
    }

    /** Высота поверхности в точке (x, z). Диагональ ячейки: (0,0)-(1,1). */
    float groundHeight(float x, float z) {
        float gx = x / CELL, gz = z / CELL;
        int ix = (int) Math.floor(gx), iz = (int) Math.floor(gz);
        float fx = gx - ix, fz = gz - iz;
        float h00 = vertexHeight(ix, iz);
        float h10 = vertexHeight(ix + 1, iz);
        float h01 = vertexHeight(ix, iz + 1);
        float h11 = vertexHeight(ix + 1, iz + 1);
        if (fx >= fz) return h00 + (h10 - h00) * fx + (h11 - h10) * fz;
        return h00 + (h11 - h01) * fx + (h01 - h00) * fz;
    }

    private void populate(Chunk c) {
        Random r = new Random(Noise.hash(c.cx, c.cz, seed * 31 + 7));
        float x0 = c.cx * CHUNK_SIZE, z0 = c.cz * CHUNK_SIZE;
        float density = forestDensity(c.cx, c.cz);

        Random plants = new Random(Noise.hash(c.cx, c.cz, seed * 31 + 19));
        int[] grassColors = {0x397A38, 0x4B8D3D, 0x5D9A42, 0x6A9E47};
        int[] flowerColors = {0xF2E4A1, 0xE7A8B5, 0xC6B3E8};
        for (int i = 0; i < 240; i++) {
            float x = x0 + plants.nextFloat() * CHUNK_SIZE;
            float z = z0 + plants.nextFloat() * CHUNK_SIZE;
            if (nearRoad(x, z, 5f) || Math.hypot(x - SHOP_X, z - SHOP_Z) < 11f) continue;
            float y = groundHeight(x, z);
            if (y < 0.7f || y > 15f) continue;
            float slope = Math.abs(groundHeight(x + 1.2f, z) - y)
                    + Math.abs(groundHeight(x, z + 1.2f) - y);
            if (slope > 0.9f) continue;
            int flower = plants.nextFloat() < 0.12f
                    ? flowerColors[plants.nextInt(flowerColors.length)] : 0;
            c.grass.add(new Grass(x, y, z, 0.75f + plants.nextFloat() * 0.65f,
                    grassColors[plants.nextInt(grassColors.length)], flower));
        }

        if (density > 0.4f) {
            Random mud = new Random(Noise.hash(c.cx, c.cz, seed * 31 + 23));
            for (int i = 0; i < 8; i++) {
                float x = x0 + mud.nextFloat() * CHUNK_SIZE;
                float z = z0 + mud.nextFloat() * CHUNK_SIZE;
                if (x * x + z * z < 22f * 22f || nearRoad(x, z, 7f)
                        || Math.hypot(x - SHOP_X, z - SHOP_Z) < 12f) continue;
                float y = groundHeight(x, z);
                if (y < 0.7f || y > 20f) continue;
                float slope = Math.abs(groundHeight(x + 1.5f, z) - y)
                        + Math.abs(groundHeight(x, z + 1.5f) - y);
                if (slope < 1.5f) c.mud.add(new MudPatch(x, y, z, 0.8f + mud.nextFloat() * 1.2f));
            }
        }

        int treeCount = (int) (density * density * 44);
        for (int i = 0; i < treeCount; i++) {
            float x = x0 + r.nextFloat() * CHUNK_SIZE;
            float z = z0 + r.nextFloat() * CHUNK_SIZE;
            float scale = 0.8f + r.nextFloat() * 0.7f;
            int kind = r.nextInt(3) == 0 ? 1 : 0;
            if (x * x + z * z < 22f * 22f) continue;
            if (nearRoad(x, z, 7f) || Math.hypot(x - SHOP_X, z - SHOP_Z) < 11f) continue;
            float y = groundHeight(x, z);
            if (y < 0.8f || y > 20f) continue;
            float slope = Math.abs(groundHeight(x + 1.5f, z) - y) + Math.abs(groundHeight(x, z + 1.5f) - y);
            if (slope > 1.6f) continue;
            c.trees.add(new Tree(x, y, z, scale, kind));
        }

        Random rocks = new Random(Noise.hash(c.cx, c.cz, seed * 31 + 29));
        int[] rockColors = {0x666B70, 0x777B7E, 0x888987, 0x595F64};
        for (int i = 0; i < 12; i++) {
            float x = x0 + rocks.nextFloat() * CHUNK_SIZE;
            float z = z0 + rocks.nextFloat() * CHUNK_SIZE;
            if (x * x + z * z < 28f * 28f || nearRoad(x, z, 7f)
                    || Math.hypot(x - SHOP_X, z - SHOP_Z) < 12f) continue;
            float y = groundHeight(x, z);
            float slope = Math.abs(groundHeight(x + 1.5f, z) - y)
                    + Math.abs(groundHeight(x, z + 1.5f) - y);
            if (y < 13f && slope < 0.9f) continue;
            float scale = 0.55f + rocks.nextFloat() * 0.9f;
            c.rocks.add(new Rock(x, y, z, scale, rocks.nextFloat() * (float) (Math.PI * 2.0),
                    rockColors[rocks.nextInt(rockColors.length)]));
        }

        if (r.nextFloat() < 0.6f) {
            int n = 1 + r.nextInt(2);
            for (int i = 0; i < n; i++) {
                float x = x0 + r.nextFloat() * CHUNK_SIZE;
                float z = z0 + r.nextFloat() * CHUNK_SIZE;
                float y = groundHeight(x, z);
                if (y < 0.4f || y > 22f || nearRoad(x, z, 5f)) continue;
                ItemType t = ItemType.randomWeighted(r.nextFloat());
                c.items.add(new WorldItem(t, x, y, z, 1 + r.nextInt(t == ItemType.FUEL || t == ItemType.MEDKIT ? 1 : 3)));
            }
        }

        if (r.nextFloat() < 0.8f) {
            float x = x0 + r.nextFloat() * CHUNK_SIZE;
            float z = z0 + r.nextFloat() * CHUNK_SIZE;
            if (!nearRoad(x, z, 5f)) {
                float rarity = r.nextFloat();
                ItemType find = rarity < 0.68f ? ItemType.OLD_COIN
                        : rarity < 0.94f ? ItemType.SILVER_RING : ItemType.ANCIENT_RELIC;
                float y = groundHeight(x, z);
                if (y > 0.4f && y < 22f) c.items.add(new WorldItem(find, x, y, z, 1, false));
            }
        }

        float zombieChance = density > 0.4f ? 0.68f : 0.38f;
        if (r.nextFloat() < zombieChance) {
            for (int attempt = 0; attempt < 12; attempt++) {
                float x = x0 + r.nextFloat() * CHUNK_SIZE;
                float z = z0 + r.nextFloat() * CHUNK_SIZE;
                if (x * x + z * z < 28f * 28f || nearRoad(x, z, 3f)
                        || Math.hypot(x - SHOP_X, z - SHOP_Z) < 16f) continue;
                float y = groundHeight(x, z);
                float slope = Math.abs(groundHeight(x + 1.2f, z) - y)
                        + Math.abs(groundHeight(x, z + 1.2f) - y);
                if (y < 0.7f || y > 20f || slope > 1.4f) continue;
                c.zombies.add(new Zombie(x, y, z));
                break;
            }
        }
    }

    boolean hitsTree(float x, float z, float radius) {
        int cx0 = chunkOf(x - radius - 1.5f), cx1 = chunkOf(x + radius + 1.5f);
        int cz0 = chunkOf(z - radius - 1.5f), cz1 = chunkOf(z + radius + 1.5f);
        for (int cz = cz0; cz <= cz1; cz++) {
            for (int cx = cx0; cx <= cx1; cx++) {
                for (Tree t : chunk(cx, cz).trees) {
                    float dx = t.x - x, dz = t.z - z;
                    float rr = radius + t.trunkRadius();
                    if (dx * dx + dz * dz < rr * rr) return true;
                }
            }
        }
        return false;
    }

    boolean hitsRock(float x, float z, float radius) {
        int cx0 = chunkOf(x - radius - 2f), cx1 = chunkOf(x + radius + 2f);
        int cz0 = chunkOf(z - radius - 2f), cz1 = chunkOf(z + radius + 2f);
        for (int cz = cz0; cz <= cz1; cz++) {
            for (int cx = cx0; cx <= cx1; cx++) {
                for (Rock rock : chunk(cx, cz).rocks) {
                    float dx = rock.x - x, dz = rock.z - z;
                    float rr = radius + rock.radius();
                    if (dx * dx + dz * dz < rr * rr) return true;
                }
            }
        }
        return false;
    }

    void addItem(ItemType type, float x, float z, int count) {
        addItem(type, x, z, count, !type.detectorFind);
    }

    void addItem(ItemType type, float x, float z, int count, boolean revealed) {
        WorldItem it = new WorldItem(type, x, groundHeight(x, z), z, count, revealed);
        chunk(chunkOf(x), chunkOf(z)).items.add(it);
    }

    void removeItem(WorldItem it) {
        chunk(chunkOf(it.x), chunkOf(it.z)).items.remove(it);
    }

    List<WorldItem> itemsNear(float x, float z, float radius) {
        List<WorldItem> out = new ArrayList<>();
        int cx0 = chunkOf(x - radius), cx1 = chunkOf(x + radius);
        int cz0 = chunkOf(z - radius), cz1 = chunkOf(z + radius);
        for (int cz = cz0; cz <= cz1; cz++) {
            for (int cx = cx0; cx <= cx1; cx++) {
                for (WorldItem it : chunk(cx, cz).items) {
                    float dx = it.x - x, dz = it.z - z;
                    if (dx * dx + dz * dz <= radius * radius) out.add(it);
                }
            }
        }
        return out;
    }

    void addZombie(float x, float z) {
        float y = groundHeight(x, z);
        chunk(chunkOf(x), chunkOf(z)).zombies.add(new Zombie(x, y, z));
    }

    void moveZombie(Zombie zombie, float x, float y, float z) {
        int oldCx = chunkOf(zombie.x), oldCz = chunkOf(zombie.z);
        int newCx = chunkOf(x), newCz = chunkOf(z);
        zombie.x = x;
        zombie.y = y;
        zombie.z = z;
        if (oldCx == newCx && oldCz == newCz) return;
        chunk(oldCx, oldCz).zombies.remove(zombie);
        chunk(newCx, newCz).zombies.add(zombie);
    }

    void removeZombie(Zombie zombie) {
        chunk(chunkOf(zombie.x), chunkOf(zombie.z)).zombies.remove(zombie);
    }

    List<Zombie> zombiesNear(float x, float z, float radius) {
        List<Zombie> out = new ArrayList<>();
        int cx0 = chunkOf(x - radius), cx1 = chunkOf(x + radius);
        int cz0 = chunkOf(z - radius), cz1 = chunkOf(z + radius);
        float radiusSq = radius * radius;
        for (int cz = cz0; cz <= cz1; cz++) {
            for (int cx = cx0; cx <= cx1; cx++) {
                for (Zombie zombie : chunk(cx, cz).zombies) {
                    float dx = zombie.x - x, dz = zombie.z - z;
                    if (dx * dx + dz * dz <= radiusSq) out.add(zombie);
                }
            }
        }
        return out;
    }
}
