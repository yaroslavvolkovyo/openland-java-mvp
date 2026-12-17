package openland;

import java.util.ArrayList;

/** Рисует мир (рельеф, вода, деревья, предметы, машину) через Renderer. */
final class SceneRenderer {
    private static final float TERRAIN_RADIUS = 98f;
    private static final float TREE_RADIUS = 88f;
    private static final float ITEM_RADIUS = 64f;
    private static final float GRASS_RADIUS = 34f;
    private static final float MUD_RADIUS = 66f;
    private static final float ROCK_RADIUS = 76f;

    private static final int WATER_COLOR = 0x1E5868;
    private static final int TRUNK = 0x3F2B1B;
    private static final int[] CROWNS = {0x1E3521, 0x294525, 0x38502A, 0x4A532D};
    private static final int SHADOW_COLOR = 0x080B06;

    private final float[] rotScratch = new float[9];
    private final float[] wheelSteer = new float[9];
    private final float[] wheelSpin = new float[9];
    private final float[] wheelLocal = new float[9];
    private final float[] wheelRotation = new float[9];
    private final float[] wheelSpoke = new float[9];
    private final float[] wheelSpokeRot = new float[9];
    private final MeshModel minicabModel;
    private final MeshModel jeepModel;
    private final MeshModel musketModel;

    SceneRenderer() {
        minicabModel = MeshModel.loadMinicab();
        jeepModel = MeshModel.loadJeep();
        musketModel = MeshModel.loadMusket();
    }

    void render(Game g, Renderer r) {
        r.begin(g.camX, g.camY, g.camZ, g.camYaw, g.camPitch);
        drawSky(g, r);
        drawWater(g.world, r, g.time);
        drawTerrain(g.world, r);
        drawRoads(g.world, r);
        drawMudPatches(g.world, r);
        drawShadows(g, r);
        drawSkidMarks(g, r);
        drawGrass(g.world, r, g.time);
        drawRocks(g.world, r);
        drawTrees(g.world, r);
        drawZombies(g.world, r);
        drawLeprechauns(g.leprechauns, r);
        drawItems(g, r);
        drawShop(g.world, r);
        drawCar(g.car, r, true);
        drawCombatEffects(g, r);
        drawSmoke(g, r);
        drawMudParticles(g, r);
        if (!g.player.inCar) drawHeldShotgun(g, r);
    }

    // ---------------------------------------------------------------- небо и свет

    /** Солнце с ореолом и мягкие облака: рисуются первыми, до рельефа. */
    private void drawSky(Game game, Renderer r) {
        float dist = 720f;
        float sx = r.camX + Renderer.SUN_X * dist;
        float sy = r.camY + Renderer.SUN_Y * dist;
        float sz = r.camZ + Renderer.SUN_Z * dist;
        r.glow(sx, sy, sz, 190f, 0xFF4A18, 0.18f);
        r.glow(sx, sy, sz, 90f, 0xFF8A2A, 0.30f);
        r.glow(sx, sy, sz, 18f, 0xFFF0B4, 0.95f);

        // Облака — светлые low-poly «шапки» в стиле остального мира.
        r.fogEnabled = false;
        r.lightingEnabled = false;
        for (int cloud = 0; cloud < 8; cloud++) {
            int h = Noise.hash(cloud, 5, 71);
            float angle = (float) (Math.PI * 2.0) * (cloud + Noise.rand01(h) * 0.55f) / 8f;
            float distance = 540f + Noise.rand01(Noise.hash(cloud, 9, 71)) * 240f;
            float elevation = 0.15f + Noise.rand01(Noise.hash(cloud, 13, 71)) * 0.20f;
            float cx = r.camX + (float) Math.sin(angle) * distance;
            float cz = r.camZ + (float) Math.cos(angle) * distance;
            float cy = r.camY + distance * (float) Math.tan(elevation) + 32f;
            float tangentX = (float) Math.cos(angle), tangentZ = -(float) Math.sin(angle);
            for (int puff = 0; puff < 5; puff++) {
                int hp = Noise.hash(cloud * 17 + puff, 3, 131);
                float along = (Noise.rand01(hp) * 2f - 1f) * 85f;
                float side = (Noise.rand01(Noise.hash(cloud * 23 + puff, 7, 131)) * 2f - 1f) * 18f;
                float lift = (Noise.rand01(Noise.hash(cloud * 29 + puff, 11, 131))) * 20f;
                float radius = 18f + Noise.rand01(Noise.hash(cloud * 31 + puff, 17, 131)) * 24f;
                float px = cx + tangentX * along + (float) Math.sin(angle) * side;
                float pz = cz + tangentZ * along + (float) Math.cos(angle) * side;
                int color = puff < 2 ? 0xCF9262 : 0xA46A48;
                r.ellipsoid(px, cy + lift, pz, radius * 1.9f, radius * 0.52f, radius,
                        color, 9, 4);
            }
        }
        r.lightingEnabled = true;
        r.fogEnabled = true;
    }

    /** Мягкие тени-пятна под машиной, деревьями, персонажами и предметами. */
    private void drawShadows(Game g, Renderer r) {
        World w = g.world;
        drawBlobShadow(w, r, g.car.x, g.car.z,
                g.car.model.halfWidth + 0.42f, 2.15f, g.car.yaw, 1.35f);

        int cx0 = World.chunkOf(r.camX - 62f), cx1 = World.chunkOf(r.camX + 62f);
        int cz0 = World.chunkOf(r.camZ - 62f), cz1 = World.chunkOf(r.camZ + 62f);
        for (int cz = cz0; cz <= cz1; cz++) {
            for (int cx = cx0; cx <= cx1; cx++) {
                for (World.Tree t : w.chunk(cx, cz).trees) {
                    if (!r.inView(t.x, t.z, 2.5f * t.scale, 58f)) continue;
                    float radius = 1.45f * t.scale;
                    drawBlobShadow(w, r, t.x - Renderer.SUN_X * 2.2f, t.z - Renderer.SUN_Z * 1.5f,
                            radius, radius, 0f, 1.05f);
                }
                for (Zombie zombie : w.chunk(cx, cz).zombies) {
                    if (!r.inView(zombie.x, zombie.z, 0.6f, 58f)) continue;
                    drawBlobShadow(w, r, zombie.x, zombie.z, 0.42f, 0.42f, 0f, 0.9f);
                }
                for (WorldItem item : w.chunk(cx, cz).items) {
                    if (!r.inView(item.x, item.z, 0.5f, 40f)) continue;
                    drawBlobShadow(w, r, item.x, item.z, 0.32f, 0.32f, 0f, 0.55f);
                }
            }
        }
        for (Leprechaun leprechaun : g.leprechauns) {
            if (!r.inView(leprechaun.x, leprechaun.z, 0.5f, 60f)) continue;
            drawBlobShadow(w, r, leprechaun.x, leprechaun.z, 0.3f, 0.3f, 0f, 0.7f);
        }
    }

    private void drawSkidMarks(Game g, Renderer r) {
        World w = g.world;
        for (Game.SkidMark mark : g.skidMarks) {
            float dx = mark.x1 - mark.x0, dz = mark.z1 - mark.z0;
            float len = (float) Math.hypot(dx, dz);
            if (len < 0.005f) continue;
            if (!r.inView((mark.x0 + mark.x1) * 0.5f, (mark.z0 + mark.z1) * 0.5f,
                    mark.halfWidth + 0.5f, 80f)) continue;
            float ox = -dz / len * mark.halfWidth, oz = dx / len * mark.halfWidth;
            float lx0 = mark.x0 + ox, lz0 = mark.z0 + oz;
            float rx0 = mark.x0 - ox, rz0 = mark.z0 - oz;
            float lx1 = mark.x1 + ox, lz1 = mark.z1 + oz;
            float rx1 = mark.x1 - ox, rz1 = mark.z1 - oz;
            float ly0 = w.groundHeight(lx0, lz0) + 0.055f;
            float ry0 = w.groundHeight(rx0, rz0) + 0.055f;
            float ly1 = w.groundHeight(lx1, lz1) + 0.055f;
            float ry1 = w.groundHeight(rx1, rz1) + 0.055f;
            float fade = mark.life / mark.maxLife;
            int alpha = Math.round((mark.onRoad ? 130f : 85f) * fade);
            int color = mark.onRoad ? 0x0F1011 : 0x2C2A20;
            r.triAlpha(lx0, ly0, lz0, rx0, ry0, rz0, rx1, ry1, rz1,
                    color, 0, 1, 0, false, alpha, false);
            r.triAlpha(lx0, ly0, lz0, rx1, ry1, rz1, lx1, ly1, lz1,
                    color, 0, 1, 0, false, alpha, false);
        }
    }

    private void drawBlobShadow(World w, Renderer r, float cx, float cz,
                                float radiusX, float radiusZ, float yaw, float strength) {
        final int sides = 9;
        final float[] scales = {1f, 0.72f, 0.42f};
        final float[] alphas = {0.10f, 0.14f, 0.18f};
        float cs = (float) Math.cos(yaw), sn = (float) Math.sin(yaw);
        float centerY = w.groundHeight(cx, cz) + 0.05f;
        for (int ring = 0; ring < scales.length; ring++) {
            float scale = scales[ring];
            int alpha = Math.round(alphas[ring] * strength * 255f);
            if (alpha <= 0) continue;
            for (int i = 0; i < sides; i++) {
                float a = (float) (Math.PI * 2.0 * i / sides);
                float b = (float) (Math.PI * 2.0 * (i + 1) / sides);
                float lx0 = (float) Math.cos(a) * radiusX * scale;
                float lz0 = (float) Math.sin(a) * radiusZ * scale;
                float lx1 = (float) Math.cos(b) * radiusX * scale;
                float lz1 = (float) Math.sin(b) * radiusZ * scale;
                float x0 = cx + lx0 * cs + lz0 * sn, z0 = cz - lx0 * sn + lz0 * cs;
                float x1 = cx + lx1 * cs + lz1 * sn, z1 = cz - lx1 * sn + lz1 * cs;
                float y0 = w.groundHeight(x0, z0) + 0.05f;
                float y1 = w.groundHeight(x1, z1) + 0.05f;
                r.triAlpha(cx, centerY, cz, x0, y0, z0, x1, y1, z1,
                        SHADOW_COLOR, 0, 1, 0, false, alpha, false);
            }
        }
    }

    private void drawWater(World w, Renderer r, float time) {
        float step = 8f, radius = 120f;
        int startX = (int) Math.floor((r.camX - radius) / step);
        int startZ = (int) Math.floor((r.camZ - radius) / step);
        int cells = (int) (radius * 2f / step);
        for (int iz = 0; iz < cells; iz++) {
            float z0 = (startZ + iz) * step, z1 = z0 + step;
            for (int ix = 0; ix < cells; ix++) {
                float x0 = (startX + ix) * step, x1 = x0 + step;
                // вода под сушей не нужна: пропускаем клетки, где рельеф целиком выше уровня воды
                if (w.groundHeight(x0, z0) > 0.12f && w.groundHeight(x1, z0) > 0.12f
                        && w.groundHeight(x0, z1) > 0.12f && w.groundHeight(x1, z1) > 0.12f) continue;
                float h00 = waterHeight(x0, z0, time), h10 = waterHeight(x1, z0, time);
                float h01 = waterHeight(x0, z1, time), h11 = waterHeight(x1, z1, time);
                int hash = Noise.hash(startX + ix, startZ + iz, 41);
                int color = shade(WATER_COLOR, 0.92f + (hash & 255) / 255f * 0.16f);
                r.tri(x0, h00, z0, x1, h10, z0, x1, h11, z1, color, 0, 1, 0, true);
                r.tri(x0, h00, z0, x1, h11, z1, x0, h01, z1, color, 0, 1, 0, true);
            }
        }
    }

    private float waterHeight(float x, float z, float time) {
        return World.WATER
                + ((float) Math.sin(x * 0.12f + time * 0.9f)
                + (float) Math.cos(z * 0.15f - time * 0.7f)) * 0.018f;
    }

    private void drawTerrain(World w, Renderer r) {
        final float cell = World.CELL;
        int cx0 = World.chunkOf(r.camX - TERRAIN_RADIUS), cx1 = World.chunkOf(r.camX + TERRAIN_RADIUS);
        int cz0 = World.chunkOf(r.camZ - TERRAIN_RADIUS), cz1 = World.chunkOf(r.camZ + TERRAIN_RADIUS);
        for (int cz = cz0; cz <= cz1; cz++) {
            for (int cx = cx0; cx <= cx1; cx++) {
                float mx = (cx + 0.5f) * World.CHUNK_SIZE, mz = (cz + 0.5f) * World.CHUNK_SIZE;
                if (!r.inView(mx, mz, World.CHUNK_SIZE * 0.72f, TERRAIN_RADIUS)) continue;
                World.Chunk c = w.chunk(cx, cz);
                for (int lz = 0; lz < World.CHUNK_CELLS; lz++) {
                    for (int lx = 0; lx < World.CHUNK_CELLS; lx++) {
                        float x0 = (cx * World.CHUNK_CELLS + lx) * cell, z0 = (cz * World.CHUNK_CELLS + lz) * cell;
                        if (!r.inView(x0 + cell * 0.5f, z0 + cell * 0.5f, cell * 0.75f, TERRAIN_RADIUS)) continue;
                        float h00 = c.h[lz * World.V + lx];
                        float h10 = c.h[lz * World.V + lx + 1];
                        float h01 = c.h[(lz + 1) * World.V + lx];
                        float h11 = c.h[(lz + 1) * World.V + lx + 1];
                        float x1 = x0 + cell, z1 = z0 + cell;
                        float avg = (h00 + h10 + h01 + h11) * 0.25f;
                        float slope = Math.max(Math.max(Math.abs(h10 - h00), Math.abs(h01 - h00)),
                                Math.max(Math.abs(h11 - h10), Math.abs(h11 - h01))) / cell;
                        int hash = Noise.hash(cx * World.CHUNK_CELLS + lx, cz * World.CHUNK_CELLS + lz, 99);
                        int color = terrainColor(avg, slope, hash, x0, z0);
                        r.tri(x0, h00, z0, x1, h10, z0, x1, h11, z1, color, 0, 1, 0, false);
                        r.tri(x0, h00, z0, x1, h11, z1, x0, h01, z1, color, 0, 1, 0, false);
                    }
                }
            }
        }
    }

    private static int terrainColor(float avg, float slope, int hash, float x, float z) {
        int base;
        float patch = Noise.fbm(x * 0.025f, z * 0.025f, 137, 2);
        float detail = Noise.fbm(x * 0.14f, z * 0.14f, 211, 2);
        if (avg < 0.7f) {
            base = blendColor(0x8B7044, 0x72582F, detail * 0.6f);       // сухой песок у воды
        } else if (avg > 25.5f) {
            base = blendColor(0x9F9A8D, 0xC5BFB0, patch);               // грязный снег
        } else if (slope > 0.88f || avg > 18.2f) {
            base = blendColor(0x49433F, 0x665E56, detail);              // скалы
        } else if (avg > 14.5f) {
            base = blendColor(0x5C5737, 0x71673C, patch);               // горная сухая трава
        } else {
            base = blendColor(0x3C5029, 0x596A31, patch);               // жухлая трава
            if (avg > 11.5f) {
                base = blendColor(base, 0x6B663A, Math.min(1f, (avg - 11.5f) / 3.2f));
            }
        }
        float j = 1f + (((hash & 255) / 255f) - 0.5f) * 0.05f;
        return shade(base, j);
    }

    private static int blendColor(int a, int b, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
        int br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
        int r = Math.round(ar + (br - ar) * t);
        int g = Math.round(ag + (bg - ag) * t);
        int bl = Math.round(ab + (bb - ab) * t);
        return (r << 16) | (g << 8) | bl;
    }

    private void drawGrass(World w, Renderer r, float time) {
        int cx0 = World.chunkOf(r.camX - GRASS_RADIUS), cx1 = World.chunkOf(r.camX + GRASS_RADIUS);
        int cz0 = World.chunkOf(r.camZ - GRASS_RADIUS), cz1 = World.chunkOf(r.camZ + GRASS_RADIUS);
        for (int cz = cz0; cz <= cz1; cz++) {
            for (int cx = cx0; cx <= cx1; cx++) {
                for (World.Grass tuft : w.chunk(cx, cz).grass) {
                    if (r.inView(tuft.x, tuft.z, 0.8f * tuft.scale, GRASS_RADIUS)) {
                        drawGrassTuft(r, tuft, time);
                    }
                }
            }
        }
    }

    private void drawGrassTuft(Renderer r, World.Grass tuft, float time) {
        float phase = (Noise.hash((int) (tuft.x * 3f), (int) (tuft.z * 3f), 17) & 0x7fffffff)
                / (float) Integer.MAX_VALUE * (float) (Math.PI * 2.0);
        float sway = (float) Math.sin(time * 1.7f + phase) * 0.07f * tuft.scale;
        for (int blade = 0; blade < 4; blade++) {
            float angle = phase + blade * 1.5708f;
            float dx = (float) Math.cos(angle), dz = (float) Math.sin(angle);
            float px = -dz * 0.075f * tuft.scale, pz = dx * 0.075f * tuft.scale;
            float height = (0.42f + blade * 0.12f) * tuft.scale;
            float rootX = tuft.x + dx * blade * 0.025f;
            float rootZ = tuft.z + dz * blade * 0.025f;
            float tipX = rootX + dx * height * 0.17f + px * 0.7f + sway;
            float tipZ = rootZ + dz * height * 0.17f + pz * 0.7f + sway * 0.6f;
            float baseY = tuft.y + 0.025f;
            int color = shade(tuft.color, 0.82f + blade * 0.12f);
            r.tri(rootX - px, baseY, rootZ - pz, rootX + px, baseY, rootZ + pz,
                    tipX, baseY + height, tipZ, color, 0, 0, 0, true);
        }
        if (tuft.flowerColor != 0) {
            r.ellipsoid(tuft.x + sway, tuft.y + 0.61f * tuft.scale, tuft.z,
                    0.075f * tuft.scale, 0.055f * tuft.scale, 0.075f * tuft.scale,
                    tuft.flowerColor, 6, 2);
        }
    }

    private void drawMudPatches(World w, Renderer r) {
        int cx0 = World.chunkOf(r.camX - MUD_RADIUS), cx1 = World.chunkOf(r.camX + MUD_RADIUS);
        int cz0 = World.chunkOf(r.camZ - MUD_RADIUS), cz1 = World.chunkOf(r.camZ + MUD_RADIUS);
        for (int cz = cz0; cz <= cz1; cz++) {
            for (int cx = cx0; cx <= cx1; cx++) {
                for (World.MudPatch patch : w.chunk(cx, cz).mud) {
                    if (!r.inView(patch.x, patch.z, patch.radius, MUD_RADIUS)) continue;
                    drawMudPatch(w, r, patch);
                }
            }
        }
    }

    private void drawMudPatch(World w, Renderer r, World.MudPatch patch) {
        int sides = 8;
        int hash = Noise.hash((int) (patch.x * 11f), (int) (patch.z * 11f), 53);
        int color = shade(0x594432, 0.88f + (hash & 255) / 255f * 0.24f);
        float centerY = w.groundHeight(patch.x, patch.z) + 0.035f;
        float phase = (hash & 0x7fffffff) / (float) Integer.MAX_VALUE * (float) (Math.PI * 2.0);
        for (int i = 0; i < sides; i++) {
            float a = phase + i * (float) (Math.PI * 2.0 / sides);
            float b = phase + (i + 1) * (float) (Math.PI * 2.0 / sides);
            float ra = patch.radius * (0.78f + 0.17f * ((Noise.hash(i, hash, 59) & 255) / 255f));
            float rb = patch.radius * (0.78f + 0.17f * ((Noise.hash(i + 1, hash, 59) & 255) / 255f));
            float ax = patch.x + (float) Math.cos(a) * ra, az = patch.z + (float) Math.sin(a) * ra;
            float bx = patch.x + (float) Math.cos(b) * rb, bz = patch.z + (float) Math.sin(b) * rb;
            float ay = w.groundHeight(ax, az) + 0.035f, by = w.groundHeight(bx, bz) + 0.035f;
            r.tri(patch.x, centerY, patch.z, ax, ay, az, bx, by, bz, color, 0, 1, 0, false);
        }
    }

    private void drawRocks(World w, Renderer r) {
        int cx0 = World.chunkOf(r.camX - ROCK_RADIUS), cx1 = World.chunkOf(r.camX + ROCK_RADIUS);
        int cz0 = World.chunkOf(r.camZ - ROCK_RADIUS), cz1 = World.chunkOf(r.camZ + ROCK_RADIUS);
        for (int cz = cz0; cz <= cz1; cz++) {
            for (int cx = cx0; cx <= cx1; cx++) {
                for (World.Rock rock : w.chunk(cx, cz).rocks) {
                    if (!r.inView(rock.x, rock.z, rock.scale, ROCK_RADIUS)) continue;
                    Mat.rotYaw(rock.rotation, rotScratch);
                    r.ellipsoid(rock.x, rock.y + 0.38f * rock.scale, rock.z,
                            0.68f * rock.scale, 0.42f * rock.scale, 0.57f * rock.scale,
                            rock.color, 8, 3);
                    if (Math.hypot(rock.x - r.camX, rock.z - r.camZ) < 38f) {
                        r.ellipsoid(rock.x + 0.34f * rock.scale, rock.y + 0.25f * rock.scale,
                                rock.z - 0.15f * rock.scale, 0.35f * rock.scale, 0.28f * rock.scale,
                                0.31f * rock.scale, shade(rock.color, 1.14f), 7, 3);
                        r.box(rotScratch, rock.x, rock.y, rock.z, -0.22f * rock.scale,
                                0.43f * rock.scale, 0.12f * rock.scale, 0.30f * rock.scale,
                                0.13f * rock.scale, 0.22f * rock.scale, shade(rock.color, 0.8f));
                    }
                }
            }
        }
    }

    private void drawRoads(World w, Renderer r) {
        for (int route = 0; route < World.roadRouteCount(); route++) {
            for (int point = 0; point + 1 < World.roadPointCount(route); point++) {
                float x0 = World.roadPointX(route, point), z0 = World.roadPointZ(route, point);
                float x1 = World.roadPointX(route, point + 1), z1 = World.roadPointZ(route, point + 1);
                float dx = x1 - x0, dz = z1 - z0;
                int steps = Math.max(1, (int) Math.ceil((float) Math.hypot(dx, dz) / 5f));
                for (int step = 0; step < steps; step++) {
                    float a = step / (float) steps, b = (step + 1) / (float) steps;
                    float sx = x0 + dx * a, sz = z0 + dz * a;
                    float ex = x0 + dx * b, ez = z0 + dz * b;
                    if (!r.inView((sx + ex) * 0.5f, (sz + ez) * 0.5f, 6f, 300f)) continue;
                    drawRoadRibbon(w, r, sx, sz, ex, ez, 4.5f, 0x55432E, 0.05f);
                    drawRoadRibbon(w, r, sx, sz, ex, ez, 3.5f, 0x292A2D, 0.09f);
                    if (route == 0 && step % 2 == 0) {
                        drawRoadRibbon(w, r, sx, sz, ex, ez, 0.10f, 0xE2A63A, 0.12f);
                    }
                }
            }
        }
    }

    private void drawRoadRibbon(World w, Renderer r, float x0, float z0, float x1, float z1,
                                float halfWidth, int color, float lift) {
        float dx = x1 - x0, dz = z1 - z0;
        float length = (float) Math.hypot(dx, dz);
        if (length < 0.001f) return;
        float ox = -dz / length * halfWidth, oz = dx / length * halfWidth;
        float lx0 = x0 + ox, lz0 = z0 + oz, rx0 = x0 - ox, rz0 = z0 - oz;
        float lx1 = x1 + ox, lz1 = z1 + oz, rx1 = x1 - ox, rz1 = z1 - oz;
        float ly0 = w.groundHeight(lx0, lz0) + lift, ry0 = w.groundHeight(rx0, rz0) + lift;
        float ly1 = w.groundHeight(lx1, lz1) + lift, ry1 = w.groundHeight(rx1, rz1) + lift;
        r.tri(lx0, ly0, lz0, rx0, ry0, rz0, rx1, ry1, rz1, color, 0, 1, 0, false);
        r.tri(lx0, ly0, lz0, rx1, ry1, rz1, lx1, ly1, lz1, color, 0, 1, 0, false);
    }

    private void drawTrees(World w, Renderer r) {
        int cx0 = World.chunkOf(r.camX - TREE_RADIUS), cx1 = World.chunkOf(r.camX + TREE_RADIUS);
        int cz0 = World.chunkOf(r.camZ - TREE_RADIUS), cz1 = World.chunkOf(r.camZ + TREE_RADIUS);
        for (int cz = cz0; cz <= cz1; cz++) {
            for (int cx = cx0; cx <= cx1; cx++) {
                float mx = (cx + 0.5f) * World.CHUNK_SIZE, mz = (cz + 0.5f) * World.CHUNK_SIZE;
                if (!r.inView(mx, mz, World.CHUNK_SIZE * 0.72f, TREE_RADIUS)) continue;
                for (World.Tree t : w.chunk(cx, cz).trees) {
                    if (!r.inView(t.x, t.z, 3f, TREE_RADIUS)) continue;
                    drawTree(r, t);
                }
            }
        }
    }

    private void drawTree(Renderer r, World.Tree t) {
        float s = t.scale;
        int hash = Noise.hash((int) t.x, (int) t.z, 3) & 0x7fffffff;
        int crown = CROWNS[hash % CROWNS.length];
        float distanceSq = (t.x - r.camX) * (t.x - r.camX) + (t.z - r.camZ) * (t.z - r.camZ);
        r.cone(t.x, t.y, t.z, 0.34f * s, 2.5f * s, TRUNK, 7);
        if (t.kind == 0) {
            r.cone(t.x, t.y + 0.55f * s, t.z, 1.55f * s, 2.35f * s, crown, 12);
            r.cone(t.x, t.y + 1.55f * s, t.z, 1.26f * s, 2.25f * s, shade(crown, 1.08f), 12);
            r.cone(t.x, t.y + 2.48f * s, t.z, 0.96f * s, 1.95f * s, crown, 11);
            r.cone(t.x, t.y + 3.27f * s, t.z, 0.64f * s, 1.55f * s, shade(crown, 1.10f), 10);
        } else {
            r.ellipsoid(t.x, t.y + 3.0f * s, t.z, 1.35f * s, 1.0f * s, 1.30f * s,
                    crown, 10, 4);
            r.ellipsoid(t.x, t.y + 4.05f * s, t.z, 0.82f * s, 0.55f * s, 0.82f * s,
                    shade(crown, 1.12f), 8, 3);
            if (distanceSq < 42f * 42f) {
                r.ellipsoid(t.x - 0.82f * s, t.y + 2.85f * s, t.z + 0.12f * s,
                        0.78f * s, 0.64f * s, 0.82f * s, shade(crown, 0.91f), 8, 3);
                r.ellipsoid(t.x + 0.78f * s, t.y + 2.92f * s, t.z - 0.1f * s,
                        0.77f * s, 0.62f * s, 0.80f * s, shade(crown, 1.06f), 8, 3);
            }
        }
    }

    private void drawItems(Game g, Renderer r) {
        World w = g.world;
        int cx0 = World.chunkOf(r.camX - ITEM_RADIUS), cx1 = World.chunkOf(r.camX + ITEM_RADIUS);
        int cz0 = World.chunkOf(r.camZ - ITEM_RADIUS), cz1 = World.chunkOf(r.camZ + ITEM_RADIUS);
        for (int cz = cz0; cz <= cz1; cz++) {
            for (int cx = cx0; cx <= cx1; cx++) {
                for (WorldItem it : w.chunk(cx, cz).items) {
                    if (!it.revealed) continue;
                    if (!r.inView(it.x, it.z, 1.5f, ITEM_RADIUS)) continue;
                    float bob = (float) Math.sin(g.time * 2f + it.phase) * 0.08f;
                    Mat.rotYaw(g.time * 1.4f + it.phase, rotScratch);
                    ItemType t = it.type;
                    drawItemModel(r, it, bob);
                    // мягкий световой маячок вместо грубого столба
                    float dx = it.x - r.camX, dz = it.z - r.camZ;
                    if (dx * dx + dz * dz > 64f) {
                        int beacon = brighten(t.color);
                        r.glow(it.x, it.y + 0.35f, it.z, 0.42f, beacon, 0.22f);
                        r.glow(it.x, it.y + 1.05f, it.z, 0.36f, beacon, 0.10f);
                        r.glow(it.x, it.y + 1.85f, it.z, 0.28f, beacon, 0.05f);
                    }
                }
            }
        }
    }

    private void drawZombies(World world, Renderer r) {
        int cx0 = World.chunkOf(r.camX - ITEM_RADIUS), cx1 = World.chunkOf(r.camX + ITEM_RADIUS);
        int cz0 = World.chunkOf(r.camZ - ITEM_RADIUS), cz1 = World.chunkOf(r.camZ + ITEM_RADIUS);
        for (int cz = cz0; cz <= cz1; cz++) {
            for (int cx = cx0; cx <= cx1; cx++) {
                for (Zombie zombie : world.chunk(cx, cz).zombies) {
                    if (!r.inView(zombie.x, zombie.z, 1.2f, ITEM_RADIUS)) continue;
                    Mat.rotYaw(zombie.yaw, rotScratch);
                    r.box(rotScratch, zombie.x, zombie.y, zombie.z,
                            0, 0.96f, 0, 0.34f, 0.45f, 0.22f, 0x389B45);
                    r.box(rotScratch, zombie.x, zombie.y, zombie.z,
                            0, 0.43f, 0, 0.34f, 0.22f, 0.23f, 0xC9363A);
                    r.box(rotScratch, zombie.x, zombie.y, zombie.z,
                            -0.46f, 0.96f, 0, 0.12f, 0.39f, 0.13f, 0x389B45);
                    r.box(rotScratch, zombie.x, zombie.y, zombie.z,
                            0.46f, 0.96f, 0, 0.12f, 0.39f, 0.13f, 0x389B45);
                    r.box(rotScratch, zombie.x, zombie.y, zombie.z,
                            -0.16f, 0.13f, 0, 0.13f, 0.17f, 0.14f, 0x505A60);
                    r.box(rotScratch, zombie.x, zombie.y, zombie.z,
                            0.16f, 0.13f, 0, 0.13f, 0.17f, 0.14f, 0x505A60);
                    r.ellipsoid(zombie.x, zombie.y + 1.60f, zombie.z,
                            0.25f, 0.28f, 0.24f, 0x89977A, 8, 4);
                    r.box(rotScratch, zombie.x, zombie.y, zombie.z,
                            -0.085f, 1.65f, 0.222f, 0.035f, 0.025f, 0.018f, 0x352E28);
                    r.box(rotScratch, zombie.x, zombie.y, zombie.z,
                            0.085f, 1.65f, 0.222f, 0.035f, 0.025f, 0.018f, 0x352E28);
                }
            }
        }
    }

    private void drawCombatEffects(Game game, Renderer r) {
        for (Game.ShotSmoke smoke : game.shotSmoke) {
            if (!r.inView(smoke.x, smoke.z, smoke.size + 0.2f, 20f)) continue;
            float fade = smoke.life / smoke.maxLife;
            r.softSprite(smoke.x, smoke.y, smoke.z, Math.max(0.06f, smoke.size * 1.9f),
                    0xD7D8D3, 0.22f + 0.28f * fade);
        }
        for (Game.BulletTracer tracer : game.bulletTracers) {
            if (!r.inView(tracer.x, tracer.z, 0.3f, 44f)) continue;
            float yaw = (float) Math.atan2(tracer.vx, tracer.vz);
            float pitch = (float) Math.atan2(tracer.vy,
                    Math.hypot(tracer.vx, tracer.vz));
            Mat.rot(yaw, pitch, 0f, rotScratch);
            r.box(rotScratch, tracer.x, tracer.y, tracer.z, 0, 0, 0,
                    0.045f, 0.035f, 0.20f, 0xFFFFC8);
            r.glow(tracer.x, tracer.y, tracer.z, 0.11f, 0xFFC45C, 0.55f);
        }
        for (Game.CombatEffect effect : game.combatEffects) {
            if (!r.inView(effect.x, effect.z, 1.6f, 40f)) continue;
            float progress = 1f - effect.life / effect.maxLife;
            float fade = 1f - progress;
            float radius = 0.28f + progress * 0.62f;
            r.glow(effect.x, effect.y, effect.z, radius * 1.65f, 0xFF9A32, 0.62f * fade);
            r.glow(effect.x, effect.y, effect.z, radius * 0.8f, 0xFFF2B8, 0.9f * fade);
        }
    }

    private void drawHeldShotgun(Game game, Renderer r) {
        float yaw = game.camYaw, pitch = game.camPitch;
        float sinYaw = (float) Math.sin(yaw), cosYaw = (float) Math.cos(yaw);
        float sinPitch = (float) Math.sin(pitch), cosPitch = (float) Math.cos(pitch);
        float forwardX = sinYaw * cosPitch, forwardY = sinPitch, forwardZ = cosYaw * cosPitch;
        float rightX = cosYaw, rightZ = -sinYaw;
        float upX = -sinYaw * sinPitch, upY = cosPitch, upZ = -cosYaw * sinPitch;
        float centerForward = Game.SHOTGUN_MUZZLE_FORWARD - 0.48f;
        float x = game.camX + forwardX * centerForward
                + rightX * Game.SHOTGUN_MUZZLE_RIGHT - upX * Game.SHOTGUN_MUZZLE_DOWN;
        float y = game.camY + forwardY * centerForward
                - upY * Game.SHOTGUN_MUZZLE_DOWN;
        float z = game.camZ + forwardZ * centerForward
                + rightZ * Game.SHOTGUN_MUZZLE_RIGHT - upZ * Game.SHOTGUN_MUZZLE_DOWN;
        // ствол смотрит почти в центр прицела: небольшой доворот к перекрестию и лёгкий наклон
        float weaponYaw = yaw - 0.05f;
        float weaponPitch = pitch + 0.01f;
        Mat.rot(weaponYaw, weaponPitch, -0.06f, rotScratch);
        musketModel.draw(r, x, y, z, rotScratch);

        if (game.shotgunFlashTimer > 0f) {
            float weaponSinYaw = (float) Math.sin(weaponYaw), weaponCosYaw = (float) Math.cos(weaponYaw);
            float weaponSinPitch = (float) Math.sin(weaponPitch), weaponCosPitch = (float) Math.cos(weaponPitch);
            float weaponForwardX = weaponSinYaw * weaponCosPitch;
            float weaponForwardY = weaponSinPitch;
            float weaponForwardZ = weaponCosYaw * weaponCosPitch;
            float weaponRightX = weaponCosYaw, weaponRightZ = -weaponSinYaw;
            float weaponUpX = -weaponSinYaw * weaponSinPitch;
            float weaponUpY = weaponCosPitch;
            float weaponUpZ = -weaponCosYaw * weaponSinPitch;
            float flashDistance = Game.SHOTGUN_MUZZLE_FORWARD + 0.13f;
            float flashX = game.camX + weaponForwardX * flashDistance
                    + weaponRightX * Game.SHOTGUN_MUZZLE_RIGHT - weaponUpX * Game.SHOTGUN_MUZZLE_DOWN;
            float flashY = game.camY + weaponForwardY * flashDistance
                    - weaponUpY * Game.SHOTGUN_MUZZLE_DOWN;
            float flashZ = game.camZ + weaponForwardZ * flashDistance
                    + weaponRightZ * Game.SHOTGUN_MUZZLE_RIGHT - weaponUpZ * Game.SHOTGUN_MUZZLE_DOWN;
            r.glow(flashX, flashY, flashZ, 0.38f, 0xFF8A28, 0.75f);
            r.glow(flashX, flashY, flashZ, 0.17f, 0xFFF2A0, 0.95f);
            r.glow(flashX + forwardX * 0.05f, flashY + forwardY * 0.05f,
                    flashZ + forwardZ * 0.05f, 0.09f, 0xFFFFE9, 0.9f);
        }
    }

    private void drawLeprechauns(java.util.List<Leprechaun> leprechauns, Renderer r) {
        for (Leprechaun leprechaun : leprechauns) {
            if (!r.inView(leprechaun.x, leprechaun.z, 1.2f, 80f)) continue;
            Mat.rotYaw(leprechaun.yaw, rotScratch);
            float run = (float) Math.sin(leprechaun.walkPhase) * 0.09f;
            r.box(rotScratch, leprechaun.x, leprechaun.y, leprechaun.z,
                    0, 0.46f, 0, 0.19f, 0.22f, 0.15f, 0x171719);
            r.box(rotScratch, leprechaun.x, leprechaun.y, leprechaun.z,
                    -0.10f, 0.16f, run, 0.07f, 0.16f, 0.07f, 0x201D20);
            r.box(rotScratch, leprechaun.x, leprechaun.y, leprechaun.z,
                    0.10f, 0.16f, -run, 0.07f, 0.16f, 0.07f, 0x201D20);
            r.box(rotScratch, leprechaun.x, leprechaun.y, leprechaun.z,
                    -0.24f, 0.50f, 0, 0.07f, 0.19f, 0.075f, 0x171719);
            r.box(rotScratch, leprechaun.x, leprechaun.y, leprechaun.z,
                    0.24f, 0.50f, 0, 0.07f, 0.19f, 0.075f, 0x171719);
            r.ellipsoid(leprechaun.x, leprechaun.y + 0.78f, leprechaun.z,
                    0.15f, 0.16f, 0.14f, 0xA8B68B, 7, 3);
            r.box(rotScratch, leprechaun.x, leprechaun.y, leprechaun.z,
                    0, 0.91f, 0, 0.19f, 0.035f, 0.18f, 0x101012);
            r.box(rotScratch, leprechaun.x, leprechaun.y, leprechaun.z,
                    0, 1.04f, 0, 0.12f, 0.11f, 0.12f, 0x121214);
            r.box(rotScratch, leprechaun.x, leprechaun.y, leprechaun.z,
                    0, 1.04f, 0.125f, 0.045f, 0.035f, 0.018f, 0xE2B431);
        }
    }

    private void drawMudParticles(Game g, Renderer r) {
        for (Game.MudParticle particle : g.mudParticles) {
            if (!r.inView(particle.x, particle.z, particle.size, 38f)) continue;
            float life = particle.life / particle.maxLife;
            float size = particle.size * (1.2f + (1f - life) * 0.9f);
            r.softSprite(particle.x, particle.y, particle.z, size, particle.color, 0.8f * life);
        }
    }

    /** Дым из-под колёс, пыль и выхлоп: сортируем по глубине для мягкого смешивания. */
    private void drawSmoke(Game g, Renderer r) {
        if (g.smokeParticles.isEmpty()) return;
        ArrayList<Game.SmokeParticle> sorted = new ArrayList<>(g.smokeParticles);
        sorted.sort((a, b) -> {
            float da = (a.x - r.camX) * (a.x - r.camX) + (a.z - r.camZ) * (a.z - r.camZ);
            float db = (b.x - r.camX) * (b.x - r.camX) + (b.z - r.camZ) * (b.z - r.camZ);
            return Float.compare(db, da);
        });
        for (Game.SmokeParticle p : sorted) {
            float fade = p.life / p.maxLife;
            float grow = 1f - fade;
            float size = p.size0 + (p.size1 - p.size0) * (float) Math.sqrt(grow);
            float alpha = p.alpha0 * fade;
            if (alpha <= 0.005f) continue;
            if (!r.inView(p.x, p.z, size, 95f)) continue;
            r.softSprite(p.x, p.y, p.z, size, p.color, alpha);
        }
    }

    private void drawItemModel(Renderer r, WorldItem item, float bob) {
        float x = item.x, y = item.y + bob, z = item.z;
        ItemType type = item.type;
        switch (type) {
            case APPLE -> {
                r.ellipsoid(x, y + 0.28f, z, 0.23f, 0.22f, 0.23f, type.color, 9, 4);
                r.cone(x, y + 0.47f, z, 0.035f, 0.11f, 0x59402A, 5);
                r.box(rotScratch, x, y, z, 0.10f, 0.49f, 0, 0.09f, 0.025f, 0.045f, 0x59A64A);
            }
            case WOOD -> {
                r.box(rotScratch, x, y + 0.20f, z, 0, 0, 0, 0.28f, 0.10f, 0.12f, type.color);
                r.box(rotScratch, x, y + 0.38f, z, 0, 0, 0.08f, 0.23f, 0.09f, 0.11f, 0xA8753D);
                r.box(rotScratch, x, y + 0.20f, z, 0.12f, 0, -0.07f, 0.035f, 0.105f, 0.13f, 0xD6B078);
            }
            case STONE -> {
                r.ellipsoid(x, y + 0.20f, z, 0.25f, 0.18f, 0.22f, type.color, 7, 3);
                r.ellipsoid(x - 0.08f, y + 0.29f, z + 0.03f, 0.11f, 0.09f, 0.10f,
                        0xA6AAB0, 6, 2);
            }
            case SCRAP -> {
                r.box(rotScratch, x, y + 0.18f, z, 0, 0, 0, 0.24f, 0.07f, 0.17f, type.color);
                r.box(rotScratch, x, y + 0.34f, z, 0.05f, 0, 0, 0.17f, 0.06f, 0.11f, 0x7F8994);
                r.box(rotScratch, x, y + 0.38f, z, -0.07f, 0, 0.03f, 0.04f, 0.10f, 0.18f, 0xD0D3D7);
            }
            case MEDKIT -> {
                r.box(rotScratch, x, y + 0.20f, z, 0, 0, 0, 0.25f, 0.19f, 0.19f, 0xF1F1E9);
                r.box(rotScratch, x, y + 0.20f, z + 0.195f, 0, 0, 0, 0.055f, 0.14f, 0.015f, 0xD74740);
                r.box(rotScratch, x, y + 0.20f, z + 0.21f, 0, 0, 0, 0.14f, 0.05f, 0.015f, 0xD74740);
            }
            case FUEL -> {
                r.box(rotScratch, x, y + 0.22f, z, 0, 0, 0, 0.19f, 0.22f, 0.15f, type.color);
                r.box(rotScratch, x, y + 0.47f, z, 0, 0, -0.015f, 0.085f, 0.035f, 0.08f, 0x343B3E);
                r.box(rotScratch, x, y + 0.48f, z - 0.11f, 0, 0, 0, 0.04f, 0.04f, 0.025f, 0x343B3E);
            }
            case OLD_COIN -> r.ellipsoid(x, y + 0.12f, z, 0.23f, 0.055f, 0.23f, type.color, 10, 3);
            case SILVER_RING -> r.torusY(x, y + 0.18f, z, 0.16f, 0.045f, 12, 6, type.color);
            case ANCIENT_RELIC -> {
                r.ellipsoid(x, y + 0.24f, z, 0.20f, 0.25f, 0.17f, type.color, 8, 4);
                r.box(rotScratch, x, y + 0.25f, z, 0, 0, 0, 0.06f, 0.24f, 0.20f, 0xE2C76A);
                r.box(rotScratch, x, y + 0.25f, z, 0, 0, 0, 0.20f, 0.06f, 0.06f, 0xE2C76A);
            }
            case SNEAKERS -> {
                for (int side : new int[]{-1, 1}) {
                    float sx = side * 0.18f;
                    r.box(rotScratch, x, y + 0.12f, z, sx, 0, 0, 0.15f, 0.055f, 0.25f, 0xF5F2E9);
                    r.box(rotScratch, x, y + 0.07f, z, sx, 0, 0, 0.16f, 0.025f, 0.26f, 0x333C46);
                    r.box(rotScratch, x, y + 0.15f, z, sx, 0, 0.08f, 0.105f, 0.035f, 0.085f, 0x46A8D0);
                }
            }
            case GOLD_INGOT -> {
                r.box(rotScratch, x, y + 0.17f, z, 0, 0, 0, 0.28f, 0.16f, 0.19f, 0xE7AA18);
                r.box(rotScratch, x, y + 0.30f, z, 0, 0, 0, 0.22f, 0.035f, 0.15f, 0xFFE16A);
                r.box(rotScratch, x, y + 0.10f, z, 0, 0, 0, 0.24f, 0.025f, 0.16f, 0xB77B0D);
            }
            default -> r.box(rotScratch, x, y + 0.3f, z, 0, 0, 0,
                    type.halfW, type.halfH, type.halfW, type.color);
        }
    }

    private static int brighten(int c) {
        int r = Math.min(255, ((c >> 16) & 255) + 70), gr = Math.min(255, ((c >> 8) & 255) + 70), b = Math.min(255, (c & 255) + 70);
        return (r << 16) | (gr << 8) | b;
    }

    private void drawShop(World w, Renderer r) {
        float x = World.SHOP_X, z = World.SHOP_Z, y = w.groundHeight(x, z);
        if (!r.inView(x, z, 8f, 150f)) return;
        r.box(Mat.IDENTITY, x, y, z, 0, 0.16f, 0, 4.18f, 0.16f, 3.18f, 0x796B58);
        r.box(Mat.IDENTITY, x, y, z, 0, 1.6f, 0, 4f, 1.6f, 3f, 0xF0D8A8);
        r.pyramid(x, y + 3.1f, z, 4.5f, 1.7f, 0xC56C4E);
        r.box(Mat.IDENTITY, x, y, z, 0, 3.13f, 4.48f, 4.55f, 0.14f, 0.12f, 0x884A3D);
        r.box(Mat.IDENTITY, x, y, z, 0, 3.13f, -4.48f, 4.55f, 0.14f, 0.12f, 0x884A3D);
        r.box(Mat.IDENTITY, x, y, z, 4.48f, 3.13f, 0, 0.12f, 0.14f, 4.48f, 0x884A3D);
        r.box(Mat.IDENTITY, x, y, z, -4.48f, 3.13f, 0, 0.12f, 0.14f, 4.48f, 0x884A3D);
        r.box(Mat.IDENTITY, x, y, z, 0, 2.72f, 3.16f, 2.5f, 0.10f, 0.26f, 0x4A7656);

        // Front awning, striped fascia and porch supports.
        r.box(Mat.IDENTITY, x, y, z, 0, 2.62f, 3.38f, 3.25f, 0.12f, 0.55f, 0xF2E5CA);
        for (int i = 0; i < 7; i++) {
            float sx = -2.72f + i * 0.91f;
            r.box(Mat.IDENTITY, x, y, z, sx, 2.60f, 3.40f, 0.34f, 0.13f, 0.56f,
                    i % 2 == 0 ? 0xC75E49 : 0xF4E9D1);
        }
        for (int side : new int[]{-1, 1}) {
            r.box(Mat.IDENTITY, x, y, z, side * 3.0f, 1.35f, 3.40f, 0.10f, 1.35f, 0.10f, 0x72563F);
            r.box(Mat.IDENTITY, x, y, z, side * 3.0f, 2.75f, 3.40f, 0.17f, 0.12f, 0.16f, 0xE6D7BC);
        }

        // Framed storefront windows and door details.
        r.box(Mat.IDENTITY, x, y, z, 0, 1.1f, 3.04f, 0.8f, 1.1f, 0.08f, 0x5D4638);
        r.box(Mat.IDENTITY, x, y, z, -2.35f, 2.0f, 3.07f, 0.62f, 0.55f, 0.08f, 0x7CC8D2);
        r.box(Mat.IDENTITY, x, y, z, 2.35f, 2.0f, 3.07f, 0.62f, 0.55f, 0.08f, 0x7CC8D2);
        for (float wx : new float[]{-2.35f, 2.35f}) {
            r.box(Mat.IDENTITY, x, y, z, wx - 0.70f, 2.0f, 3.17f, 0.08f, 0.66f, 0.07f, 0xF4E4C6);
            r.box(Mat.IDENTITY, x, y, z, wx + 0.70f, 2.0f, 3.17f, 0.08f, 0.66f, 0.07f, 0xF4E4C6);
            r.box(Mat.IDENTITY, x, y, z, wx, 2.64f, 3.17f, 0.78f, 0.08f, 0.07f, 0xF4E4C6);
            r.box(Mat.IDENTITY, x, y, z, wx, 1.36f, 3.17f, 0.78f, 0.08f, 0.07f, 0xF4E4C6);
            r.box(Mat.IDENTITY, x, y, z, wx, 2.0f, 3.18f, 0.035f, 0.55f, 0.035f, 0xF4E4C6);
        }
        r.box(Mat.IDENTITY, x, y, z, 0, 2.95f, 3.15f, 1.24f, 0.20f, 0.11f, 0x3E654B);
        r.box(Mat.IDENTITY, x, y, z, 0, 2.95f, 3.28f, 1.12f, 0.10f, 0.025f, 0xE8D59D);
        r.box(Mat.IDENTITY, x, y, z, 0.61f, 1.10f, 3.16f, 0.045f, 0.045f, 0.035f, 0xDAB85C);
        r.box(Mat.IDENTITY, x, y, z, 0, 0.06f, 3.46f, 1.05f, 0.08f, 0.52f, 0xB9AA8F);

        // Planters and a small roof vent make the shop read as a lived-in place.
        for (int side : new int[]{-1, 1}) {
            float px = side * 3.45f, pz = 3.95f;
            r.box(Mat.IDENTITY, x, y, z, px, 0.23f, pz, 0.48f, 0.23f, 0.42f, 0x9B6848);
            r.box(Mat.IDENTITY, x, y, z, px, 0.48f, pz, 0.36f, 0.08f, 0.31f, 0x493E30);
            r.ellipsoid(px, y + 0.78f, pz, 0.34f, 0.34f, 0.32f,
                    side < 0 ? 0x43894A : 0x568F45, 8, 3);
        }
        r.box(Mat.IDENTITY, x, y, z, -2.3f, 4.15f, -1.6f, 0.34f, 0.8f, 0.34f, 0x7F5847);
        drawRouletteTable(w, r, x + 6f, z + 2f);
    }

    private void drawRouletteTable(World w, Renderer r, float x, float z) {
        float y = w.groundHeight(x, z);
        r.box(Mat.IDENTITY, x, y, z, 0, 0.76f, 0, 1.25f, 0.10f, 0.95f, 0x594431);
        for (int sx : new int[]{-1, 1}) {
            for (int sz : new int[]{-1, 1}) {
                r.box(Mat.IDENTITY, x, y, z, sx * 0.95f, 0.38f, sz * 0.67f,
                        0.09f, 0.38f, 0.09f, 0x47372B);
            }
        }
        float wheelY = y + 0.89f;
        r.ellipsoid(x, wheelY, z, 0.72f, 0.06f, 0.72f, 0x252A28, 12, 3);
        float segment = (float) (Math.PI * 2.0 / 37.0);
        for (int pocket = 0; pocket < 37; pocket++) {
            float a = (float) (-Math.PI / 2.0 + pocket * segment);
            float b = a + segment;
            int color = switch (Game.rouletteColorAtPocket(pocket)) {
                case RED -> 0xB52D2A;
                case BLACK -> 0x252B2D;
                case GREEN -> 0x217648;
            };
            r.tri(x, wheelY + 0.065f, z,
                    x + (float) Math.cos(a) * 0.62f, wheelY + 0.065f, z + (float) Math.sin(a) * 0.62f,
                    x + (float) Math.cos(b) * 0.62f, wheelY + 0.065f, z + (float) Math.sin(b) * 0.62f,
                    color, 0, 1, 0, false);
        }
        r.torusY(x, wheelY + 0.065f, z, 0.65f, 0.035f, 24, 6, 0xD6B86F);
        r.ellipsoid(x + 0.33f, wheelY + 0.12f, z - 0.21f,
                0.06f, 0.045f, 0.06f, 0xF5E9CF, 6, 2);
    }

    private void drawCar(Car car, Renderer r, boolean drawRoof) {
        if (!r.inView(car.x, car.z, 4f, 130f)) return;
        float[] R = car.R;
        float x = car.x, y = car.y, z = car.z;
        if (car.model == VehicleModel.MINICAB || car.model == VehicleModel.JEEP) {
            (car.model == VehicleModel.MINICAB ? minicabModel : jeepModel).draw(r, x, y, z, R);
            for (int sx = -1; sx <= 1; sx += 2) {
                for (int sz = -1; sz <= 1; sz += 2) {
                    drawWheel(car, r, sx, sz);
                }
            }
            drawCarTurret(car, r);
            drawCarLights(car, r, car.model.frontAxleZ + 0.42f, 0.70f);
            return;
        }
        boolean priora = false;
        r.box(R, x, y, z, 0, 0.50f, 0, car.model.halfWidth * 0.94f, 0.12f, 1.92f, 0x292D30);
        r.box(R, x, y, z, 0, 0.75f, 0, car.model.halfWidth, 0.28f, 2.10f, car.model.color);
        if (priora) {
            r.box(R, x, y, z, 0, 0.88f, 1.30f, 0.83f, 0.13f, 0.65f,
                    shade(car.model.color, 1.22f));
            r.box(R, x, y, z, 0, 0.86f, -1.42f, 0.82f, 0.12f, 0.48f,
                    shade(car.model.color, 0.88f));
        } else {
            r.box(R, x, y, z, 0, 0.88f, 1.30f, car.model.halfWidth * 0.82f, 0.13f, 0.69f,
                    shade(car.model.color, 1.12f));
            r.box(R, x, y, z, 0, 0.88f, -1.30f, car.model.halfWidth * 0.80f, 0.13f, 0.67f,
                    shade(car.model.color, 0.92f));
        }
        if (priora) {
            drawPrioraWindows(car, r);
        } else {
            r.box(R, x, y, z, 0, 1.35f, -0.30f, 0.80f, 0.35f, 1.00f, 0x8FB8D8);
        }
        if (drawRoof) {                                                      // изнутри крышу не рисуем
            r.box(R, x, y, z, 0, 1.73f, -0.30f, 0.82f, 0.04f, 1.02f, car.model.color);
        }
        if (car.model == VehicleModel.JEEP) {
            r.box(R, x, y, z, 0, 1.0f, -1.35f, 0.78f, 0.20f, 0.72f, 0xA77A36);
            r.box(R, x, y, z, -0.72f, 1.27f, -1.35f, 0.06f, 0.24f, 0.76f, 0xB8893C);
            r.box(R, x, y, z, 0.72f, 1.27f, -1.35f, 0.06f, 0.24f, 0.76f, 0xB8893C);
        } else if (car.model == VehicleModel.OFFROAD) {
            r.box(R, x, y, z, 0, 2.12f, -0.25f, 0.72f, 0.06f, 0.82f, 0x303B34);
        }
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sz = -1; sz <= 1; sz += 2) {
                drawWheel(car, r, sx, sz);
            }
            r.box(R, x, y, z, sx * (car.model.halfWidth + 0.015f), 0.77f, 0.15f,
                    0.025f, 0.075f, 1.12f, 0x34383A);
            r.box(R, x, y, z, sx * 0.52f, 1.04f, 0.72f, 0.06f, 0.035f, 0.13f, 0x24282B);
            r.box(R, x, y, z, sx * 0.91f, 1.50f, 0.44f, 0.12f, 0.08f, 0.12f, 0x34383A);
            r.box(R, x, y, z, sx * 0.60f, 0.83f, 2.12f, 0.21f, 0.11f, 0.035f, 0xFFF2C2);
            r.box(R, x, y, z, sx * 0.60f, 0.83f, -2.12f, 0.21f, 0.11f, 0.035f, 0xE34337);
        }
        r.box(R, x, y, z, 0, 0.60f, 2.13f, 0.82f, 0.11f, 0.07f, 0x70777A);
        r.box(R, x, y, z, 0, 0.60f, -2.13f, 0.82f, 0.11f, 0.07f, 0x70777A);
        drawCarTurret(car, r);
        drawCarLights(car, r, 2.02f, 0.83f);
        if (priora) drawPrioraTrim(car, r);
    }

    /** Кустарная турель на крыше — визуальный привет Death Rally. */
    private void drawCarTurret(Car car, Renderer r) {
        float[] R = car.R;
        float roofY = car.model == VehicleModel.MINICAB ? 1.68f
                : car.model == VehicleModel.JEEP ? 1.73f : 2.17f;
        float z = car.model == VehicleModel.MINICAB ? 0.38f : -0.12f;
        int steel = 0x3A3B3D;
        int dark = 0x1C1C1E;
        int rust = 0x7A3E20;
        r.box(R, car.x, car.y, car.z, 0, roofY + 0.04f, z, 0.36f, 0.07f, 0.42f, rust);
        r.box(R, car.x, car.y, car.z, 0, roofY + 0.13f, z, 0.25f, 0.12f, 0.28f, dark);
        r.box(R, car.x, car.y, car.z, 0, roofY + 0.27f, z + 0.02f, 0.19f, 0.11f, 0.24f, steel);
        r.box(R, car.x, car.y, car.z, -0.11f, roofY + 0.27f, z + 0.72f,
                0.045f, 0.055f, 0.68f, 0x2C2D30);
        r.box(R, car.x, car.y, car.z, 0.11f, roofY + 0.27f, z + 0.72f,
                0.045f, 0.055f, 0.68f, 0x2D2E31);
        r.box(R, car.x, car.y, car.z, 0, roofY + 0.40f, z + 0.18f,
                0.27f, 0.05f, 0.10f, 0x55585B);
        r.box(R, car.x, car.y, car.z, 0, roofY + 0.50f, z - 0.06f,
                0.06f, 0.06f, 0.06f, 0xE03C28);
    }

    /** Тёплое свечение фар и красные габариты для сумеречной атмосферы. */
    private void drawCarLights(Car car, Renderer r, float frontZ, float lightY) {
        float[] R = car.R;
        for (int side = -1; side <= 1; side += 2) {
            float hx = side * 0.58f;
            float hwX = car.x + R[0] * hx + R[1] * lightY + R[2] * frontZ;
            float hwY = car.y + R[3] * hx + R[4] * lightY + R[5] * frontZ;
            float hwZ = car.z + R[6] * hx + R[7] * lightY + R[8] * frontZ;
            r.glow(hwX, hwY, hwZ, 0.30f, 0xFFD68A, 0.26f);
            float tz = car.model.rearAxleZ - 0.55f;
            float twX = car.x + R[0] * hx + R[1] * lightY + R[2] * tz;
            float twY = car.y + R[3] * hx + R[4] * lightY + R[5] * tz;
            float twZ = car.z + R[6] * hx + R[7] * lightY + R[8] * tz;
            r.glow(twX, twY, twZ, 0.20f, 0xFF3A22, 0.30f);
        }
    }

    private void drawPrioraWindows(Car car, Renderer r) {
        drawCarPanel(car, r,
                -0.66f, 1.10f, 0.70f, 0.66f, 1.10f, 0.70f,
                0.57f, 1.67f, 0.42f, -0.57f, 1.67f, 0.42f,
                0, 0.3f, 1, 0x20272D);
        drawCarPanel(car, r,
                -0.58f, 1.67f, -0.82f, 0.58f, 1.67f, -0.82f,
                0.66f, 1.10f, -1.12f, -0.66f, 1.10f, -1.12f,
                0, 0.3f, -1, 0x20272D);
        drawCarPanel(car, r,
                -0.815f, 1.12f, 0.32f, -0.815f, 1.12f, -0.24f,
                -0.815f, 1.62f, -0.30f, -0.815f, 1.62f, 0.25f,
                -1, 0, 0, 0x242B31);
        drawCarPanel(car, r,
                -0.815f, 1.12f, -0.43f, -0.815f, 1.12f, -0.99f,
                -0.815f, 1.62f, -0.84f, -0.815f, 1.62f, -0.49f,
                -1, 0, 0, 0x242B31);
        drawCarPanel(car, r,
                0.815f, 1.12f, -0.24f, 0.815f, 1.12f, 0.32f,
                0.815f, 1.62f, 0.25f, 0.815f, 1.62f, -0.30f,
                1, 0, 0, 0x242B31);
        drawCarPanel(car, r,
                0.815f, 1.12f, -0.99f, 0.815f, 1.12f, -0.43f,
                0.815f, 1.62f, -0.49f, 0.815f, 1.62f, -0.84f,
                1, 0, 0, 0x242B31);
        for (int side : new int[]{-1, 1}) {
            r.box(car.R, car.x, car.y, car.z, side * 0.84f, 1.40f, 0.29f,
                    0.025f, 0.30f, 0.035f, 0x111418);
            r.box(car.R, car.x, car.y, car.z, side * 0.84f, 1.40f, -0.34f,
                    0.025f, 0.29f, 0.035f, 0x111418);
            r.box(car.R, car.x, car.y, car.z, side * 0.84f, 1.40f, -1.05f,
                    0.025f, 0.29f, 0.035f, 0x111418);
        }
    }

    private void drawCarPanel(Car car, Renderer r,
                              float x0, float y0, float z0, float x1, float y1, float z1,
                              float x2, float y2, float z2, float x3, float y3, float z3,
                              float nx, float ny, float nz, int color) {
        float ax = car.wx(x0, y0, z0), ay = car.wy(x0, y0, z0), az = car.wz(x0, y0, z0);
        float bx = car.wx(x1, y1, z1), by = car.wy(x1, y1, z1), bz = car.wz(x1, y1, z1);
        float cx = car.wx(x2, y2, z2), cy = car.wy(x2, y2, z2), cz = car.wz(x2, y2, z2);
        float dx = car.wx(x3, y3, z3), dy = car.wy(x3, y3, z3), dz = car.wz(x3, y3, z3);
        float wnx = car.R[0] * nx + car.R[1] * ny + car.R[2] * nz;
        float wny = car.R[3] * nx + car.R[4] * ny + car.R[5] * nz;
        float wnz = car.R[6] * nx + car.R[7] * ny + car.R[8] * nz;
        r.tri(ax, ay, az, bx, by, bz, cx, cy, cz, color, wnx, wny, wnz, false);
        r.tri(ax, ay, az, cx, cy, cz, dx, dy, dz, color, wnx, wny, wnz, false);
    }

    private void drawPrioraTrim(Car car, Renderer r) {
        float[] R = car.R;
        float x = car.x, y = car.y, z = car.z;
        r.box(R, x, y, z, 0, 0.69f, 2.16f, 0.43f, 0.10f, 0.035f, 0x252A2E);
        r.box(R, x, y, z, 0, 0.69f, 2.20f, 0.045f, 0.035f, 0.018f, 0xA9AEB0);
        r.box(R, x, y, z, 0, 0.55f, 2.18f, 0.65f, 0.06f, 0.05f, 0x17191D);
        r.box(R, x, y, z, 0, 0.55f, -2.17f, 0.66f, 0.06f, 0.05f, 0x17191D);
        for (int side : new int[]{-1, 1}) {
            r.box(R, x, y, z, side * 0.90f, 1.05f, 0.18f, 0.018f, 0.025f, 0.075f, 0xAEB3B6);
            r.box(R, x, y, z, side * 0.90f, 0.79f, 0.76f, 0.018f, 0.20f, 0.015f, 0x101215);
            r.box(R, x, y, z, side * 0.90f, 0.79f, -0.83f, 0.018f, 0.20f, 0.015f, 0x101215);
        }
    }

    private void drawWheel(Car car, Renderer r, int side, int axle) {
        float steer = axle > 0 ? car.steer : 0f;
        float cs = (float) Math.cos(steer), ss = (float) Math.sin(steer);
        float cr = (float) Math.cos(car.wheelRotation), sr = (float) Math.sin(car.wheelRotation);
        wheelSteer[0] = cs; wheelSteer[1] = 0; wheelSteer[2] = ss;
        wheelSteer[3] = 0;  wheelSteer[4] = 1; wheelSteer[5] = 0;
        wheelSteer[6] = -ss; wheelSteer[7] = 0; wheelSteer[8] = cs;
        wheelSpin[0] = 1; wheelSpin[1] = 0; wheelSpin[2] = 0;
        wheelSpin[3] = 0; wheelSpin[4] = cr; wheelSpin[5] = -sr;
        wheelSpin[6] = 0; wheelSpin[7] = sr; wheelSpin[8] = cr;
        Mat.mul(wheelSteer, wheelSpin, wheelLocal);
        Mat.mul(car.R, wheelLocal, wheelRotation);

        float radius = car.model.visualWheelRadius;
        float halfWidth = car.model.visualWheelWidth;
        float localX = side * car.model.wheelTrackX;
        float localZ = axle > 0 ? car.model.frontAxleZ : car.model.rearAxleZ;
        float wx = car.wx(localX, radius, localZ);
        float wy = car.wy(localX, radius, localZ);
        float wz = car.wz(localX, radius, localZ);

        // шина
        r.cylinderX(wheelRotation, wx, wy, wz, halfWidth, radius, 16, 0x121314);
        // диск (снаружи шины, иначе его закроет торец покрышки)
        r.cylinderX(wheelRotation, wx, wy, wz, halfWidth * 1.025f, radius * 0.61f, 12, 0x3D4347);
        for (int spoke = 0; spoke < 4; spoke++) {
            float a = (float) (Math.PI * 2.0 * spoke / 4.0);
            Mat.rot(0f, a, 0f, wheelSpokeRot);
            Mat.mul(wheelRotation, wheelSpokeRot, wheelSpoke);
            r.box(wheelSpoke, wx, wy, wz, 0, 0, 0,
                    halfWidth * 0.56f, radius * 0.065f, radius * 0.55f, 0xCDD3D7);
        }
        // ступица
        r.cylinderX(wheelRotation, wx, wy, wz, halfWidth * 1.06f, radius * 0.20f, 10, 0xDDE1E4);
    }

    private static int shade(int color, float factor) {
        int red = Math.min(255, Math.max(0, Math.round(((color >> 16) & 255) * factor)));
        int green = Math.min(255, Math.max(0, Math.round(((color >> 8) & 255) * factor)));
        int blue = Math.min(255, Math.max(0, Math.round((color & 255) * factor)));
        return red << 16 | green << 8 | blue;
    }
}
