package openland;

import static java.awt.event.KeyEvent.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Вся игровая логика: ходьба, вождение, подбор предметов, инвентарь, выживание. */
final class Game {
    static final float SENSITIVITY = 0.0024f;
    static final float INTERACT_CAR_DIST = 4.5f;
    static final float ROULETTE_SPIN_DURATION = 3.2f;
    private static final float SHOTGUN_RANGE = 24f;
    private static final float LEPRECHAUN_SPAWN_INTERVAL = 300f;
    static final float SHOTGUN_MUZZLE_FORWARD = 1.4f;
    static final float SHOTGUN_MUZZLE_RIGHT = 0.30f;
    static final float SHOTGUN_MUZZLE_DOWN = 0.34f;
    private static final int[] ROULETTE_NUMBERS = {
            0, 32, 15, 19, 4, 21, 2, 25, 17, 34, 6, 27, 13, 36, 11, 30, 8, 23, 10,
            5, 24, 16, 33, 1, 20, 14, 31, 9, 22, 18, 29, 7, 28, 12, 35, 3, 26
    };

    enum RouletteColor { RED, BLACK, GREEN }

    static final class MudParticle {
        float x, y, z, vx, vy, vz, life;
        final float maxLife, size;
        final int color;

        MudParticle(float x, float y, float z, float vx, float vy, float vz,
                    float life, float size, int color) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.vx = vx;
            this.vy = vy;
            this.vz = vz;
            this.life = life;
            this.maxLife = life;
            this.size = size;
            this.color = color;
        }
    }

    static final class CombatEffect {
        final float x, y, z, maxLife;
        float life;

        CombatEffect(float x, float y, float z, float life) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.life = life;
            this.maxLife = life;
        }
    }

    static final class BulletTracer {
        float x, y, z, life;

        BulletTracer(float x, float y, float z, float vx, float vy, float vz) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.vx = vx;
            this.vy = vy;
            this.vz = vz;
            life = 0.4f;
        }

        final float vx, vy, vz;
    }

    /** Тёмный след от покрышек на земле во время заноса. */
    static final class SkidMark {
        final float x0, z0, x1, z1, halfWidth, maxLife;
        final boolean onRoad;
        float life;

        SkidMark(float x0, float z0, float x1, float z1, float halfWidth, boolean onRoad) {
            this.x0 = x0; this.z0 = z0; this.x1 = x1; this.z1 = z1;
            this.halfWidth = halfWidth;
            this.onRoad = onRoad;
            this.maxLife = onRoad ? 7f : 4.5f;
            this.life = maxLife;
        }
    }

    /** Лёгкий дым/пыль: дым из-под колёс, пыль с грунта, выхлоп. */
    static final class SmokeParticle {
        float x, y, z, vx, vy, vz, life;
        final float maxLife, size0, size1, alpha0, drag;
        final int color;

        SmokeParticle(float x, float y, float z, float vx, float vy, float vz,
                      float life, float size0, float size1, float alpha0, int color, float drag) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.vx = vx;
            this.vy = vy;
            this.vz = vz;
            this.life = life;
            this.maxLife = life;
            this.size0 = size0;
            this.size1 = size1;
            this.alpha0 = alpha0;
            this.color = color;
            this.drag = drag;
        }
    }

    static final class ShotSmoke {
        float x, y, z, vx, vy, vz, life, size;
        final float maxLife;

        ShotSmoke(float x, float y, float z, float vx, float vy, float vz, float life) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.vx = vx;
            this.vy = vy;
            this.vz = vz;
            this.life = life;
            this.maxLife = life;
            this.size = 0.035f;
        }
    }

    private static final class ShotHit {
        final Zombie zombie;
        final Leprechaun leprechaun;
        final boolean headshot;
        final float distance;

        ShotHit(Zombie zombie, boolean headshot, float distance) {
            this.zombie = zombie;
            this.leprechaun = null;
            this.distance = distance;
            this.headshot = headshot;
        }

        ShotHit(Leprechaun leprechaun, boolean headshot, float distance) {
            this.zombie = null;
            this.leprechaun = leprechaun;
            this.distance = distance;
            this.headshot = headshot;
        }
    }

    final World world = new World(7);
    final Player player = new Player();
    final Car car;
    final Inventory inventory = new Inventory(4, 4);
    final Input input = new Input();
    final ArrayList<MudParticle> mudParticles = new ArrayList<>();
    final ArrayList<SmokeParticle> smokeParticles = new ArrayList<>();
    final ArrayList<SkidMark> skidMarks = new ArrayList<>();
    final ArrayList<CombatEffect> combatEffects = new ArrayList<>();
    final ArrayList<BulletTracer> bulletTracers = new ArrayList<>();
    final ArrayList<ShotSmoke> shotSmoke = new ArrayList<>();
    final ArrayList<Leprechaun> leprechauns = new ArrayList<>();
    private final Random rouletteRandom = new Random();
    private final Random mudRandom = new Random();
    private final Random combatRandom = new Random();
    private float leprechaunSpawnTimer = LEPRECHAUN_SPAWN_INTERVAL;

    boolean captured;       // мышь захвачена, игра идёт
    boolean inventoryOpen;
    boolean storeOpen;
    boolean rouletteOpen;
    boolean rouletteSpinning;
    boolean trunkOpen;
    int selected;           // выбранный слот инвентаря
    int dragFrom = -1;      // слот, из которого тащат предмет
    boolean dragFromTrunk;
    float lookYaw;          // поворот головы относительно машины
    float time;
    int cash;
    float detectorTimer;
    float detectorStrength;
    int detectorDistance;
    WorldItem detectorTarget;
    float shotgunCooldown;
    float shotgunFlashTimer;
    float hitMarkerTimer;
    float headshotMarkerTimer;
    int rouletteBetSlot = -1;
    int rouletteBetValue;
    int rouletteResultNumber = -1;
    int rouletteLastPayout;
    boolean rouletteLastWon;
    ItemType rouletteBetType;
    RouletteColor rouletteSelectedColor = RouletteColor.RED;
    RouletteColor rouletteResultColor;
    float rouletteAngle;
    float rouletteSpinTimer;
    private float rouletteStartAngle;
    private float rouletteTargetAngle;
    private float mudEmitTimer;
    private float smokeEmitTimer;
    private float exhaustTimer;
    private final float[] skidLastX = new float[2];
    private final float[] skidLastZ = new float[2];
    private final boolean[] skidActive = new boolean[2];

    // камера (читается рендерером)
    float camX, camY, camZ, camYaw, camPitch;

    // интерфейс
    String message = "";
    float messageTimer;
    String prompt;
    WorldItem targetItem;
    float shake;

    Game() {
        player.x = 0;
        player.z = 0;
        player.y = world.groundHeight(0, 0);
        player.yaw = 0.25f;
        car = new Car(7f, 15f, 0.6f, VehicleModel.MINICAB);
        car.alignToGround(world, 1f);
        car.alignToGround(world, 1f);

        // стартовые предметы рядом с поляной
        world.addItem(ItemType.FUEL, 9f, 6f, 1);
        world.addItem(ItemType.APPLE, -5f, 8f, 3);
        world.addItem(ItemType.WOOD, -8f, -4f, 5);
        world.addItem(ItemType.STONE, 5f, -7f, 4);
        world.addItem(ItemType.MEDKIT, -10f, 14f, 1);
        world.addItem(ItemType.SCRAP, 14f, -2f, 3);
        world.addItem(ItemType.OLD_COIN, 12f, -13f, 1);
        world.addZombie(5.1f, 20f);
        world.addZombie(-16f, 18f);
        world.addZombie(19f, -20f);
        inventory.add(ItemType.APPLE, 2);
        inventory.equipment = new ItemStack(ItemType.METAL_DETECTOR, 1);

        updateCamera();
        spawnLeprechaun();
    }

    // ------------------------------------------------------------------ главный цикл

    void update(float dt) {
        if (!captured) {                 // пауза до клика мышью
            input.pressed.clear();
            input.mouseDx = input.mouseDy = 0;
            return;
        }
        time += dt;
        handleLook(dt);
        handleKeys();
        updateRoulette(dt);
        if (player.inCar) updateDriving(dt);
        else if (!storeOpen && !trunkOpen) updateWalking(dt);
        updateZombies(dt);
        updateLeprechauns(dt);
        updateCombatEffects(dt);
        car.alignToGround(world, Math.min(1f, dt * 4f));
        updateMudParticles(dt);
        updateSmokeParticles(dt);
        updateSurvival(dt);
        updateDetector(dt);
        updateCamera();
        updateTarget();
        if (messageTimer > 0) messageTimer -= dt;
    }

    private void handleLook(float dt) {
        float dx = input.mouseDx, dy = input.mouseDy;
        input.mouseDx = input.mouseDy = 0;
        if (inventoryOpen || storeOpen || trunkOpen) return;
        float arrowYaw = ((input.isDown(VK_RIGHT) ? 1 : 0) - (input.isDown(VK_LEFT) ? 1 : 0)) * 2.0f * dt;
        float arrowPitch = ((input.isDown(VK_UP) ? 1 : 0) - (input.isDown(VK_DOWN) ? 1 : 0)) * 1.5f * dt;
        float dyaw = dx * SENSITIVITY + arrowYaw;
        float dpitch = -dy * SENSITIVITY + arrowPitch;
        if (player.inCar) {
            lookYaw = clamp(lookYaw + dyaw, -2.4f, 2.4f);
            if (dyaw == 0f) lookYaw *= Math.max(0f, 1f - dt * 1.5f);    // плавно возвращаем взгляд вперёд
        } else {
            player.yaw += dyaw;
        }
        player.pitch = clamp(player.pitch + dpitch, -1.45f, 1.45f);
    }

    private void handleKeys() {
        Integer k;
        while ((k = input.pressed.poll()) != null) {
            if (storeOpen) {
                if (rouletteOpen) {
                    switch (k) {
                        case VK_E, VK_ESCAPE -> closeRoulette();
                        case VK_SPACE -> startRouletteSpin();
                        case VK_R -> chooseRouletteColor(RouletteColor.RED);
                        case VK_B -> chooseRouletteColor(RouletteColor.BLACK);
                        case VK_G -> chooseRouletteColor(RouletteColor.GREEN);
                        case VK_1, VK_2, VK_3, VK_4 -> placeRouletteBet(k - VK_1);
                        default -> { }
                    }
                } else {
                    switch (k) {
                        case VK_E, VK_ESCAPE -> storeOpen = false;
                        case VK_1 -> sellFinds();
                        case VK_2 -> buyNextVehicle();
                        case VK_3 -> openRoulette();
                        default -> { }
                    }
                }
                continue;
            }
            if (trunkOpen) {
                switch (k) {
                    case VK_E, VK_ESCAPE -> closeTrunk();
                    case VK_V -> {
                        closeTrunk();
                        if (!player.inCar && Math.hypot(car.x - player.x, car.z - player.z) < INTERACT_CAR_DIST) {
                            enterCar();
                        }
                    }
                    default -> { }
                }
                continue;
            }
            switch (k) {
                case VK_E -> interact();
                case VK_I, VK_TAB -> toggleInventory();
                case VK_Q -> dropSelected();
                case VK_F -> useSlot(selected);
                case VK_G -> startDetector();
                case VK_V -> {
                    if (!player.inCar && Math.hypot(car.x - player.x, car.z - player.z) < INTERACT_CAR_DIST) enterCar();
                }
                case VK_1, VK_2, VK_3, VK_4 -> selected = k - VK_1;
                case VK_ESCAPE -> {
                    if (inventoryOpen) toggleInventory();
                    else captured = false;
                }
                default -> { }
            }
        }
        if (input.wheel != 0 && !inventoryOpen && !storeOpen && !trunkOpen) {
            int base = selected < inventory.slots.length ? selected : 0;
            selected = Math.floorMod(base + input.wheel, inventory.slots.length);
        }
        input.wheel = 0;
    }

    void toggleInventory() {
        inventoryOpen = !inventoryOpen;
        dragFrom = -1;
    }

    // ------------------------------------------------------------------ ходьба

    private void updateWalking(float dt) {
        boolean ctrl = !inventoryOpen && !storeOpen && !trunkOpen;
        float fi = 0, si = 0;
        if (ctrl) {
            fi = (input.isDown(VK_W) ? 1 : 0) - (input.isDown(VK_S) ? 1 : 0);
            si = (input.isDown(VK_D) ? 1 : 0) - (input.isDown(VK_A) ? 1 : 0);
        }
        float len = (float) Math.hypot(fi, si);
        if (len > 1f) {
            fi /= len;
            si /= len;
        }
        boolean sprint = ctrl && input.isDown(VK_SHIFT) && fi > 0 && player.hunger > 5f;
        float ground = world.groundHeight(player.x, player.z);
        boolean inWater = ground < World.WATER - 0.2f && player.y <= ground + 0.05f;
        float speed = (sprint ? 8.5f : 4.6f) * (inWater ? 0.5f : 1f);

        float sy = (float) Math.sin(player.yaw), cy = (float) Math.cos(player.yaw);
        float tx = (sy * fi + cy * si) * speed, tz = (cy * fi - sy * si) * speed;
        float k = Math.min(1f, dt * (player.onGround ? 12f : 3f));
        player.vx += (tx - player.vx) * k;
        player.vz += (tz - player.vz) * k;

        float nx = player.x + player.vx * dt;
        if (!blockedOnFoot(nx, player.z)) player.x = nx;
        else player.vx = 0;
        float nz = player.z + player.vz * dt;
        if (!blockedOnFoot(player.x, nz)) player.z = nz;
        else player.vz = 0;

        if (ctrl && input.isDown(VK_SPACE) && player.onGround) {
            player.vy = 6.8f;
            player.onGround = false;
        }
        player.vy -= 22f * dt;
        player.y += player.vy * dt;
        float g = world.groundHeight(player.x, player.z);
        if (player.y <= g) {
            player.y = g;
            player.vy = 0;
            player.onGround = true;
        } else if (player.onGround && player.y - g < 0.4f && player.vy <= 0) {
            player.y = g;       // прилипаем к склону при спуске
            player.vy = 0;
        } else {
            player.onGround = false;
        }
        if (sprint) player.hunger = Math.max(0f, player.hunger - dt * 0.15f);
    }

    private boolean blockedOnFoot(float x, float z) {
        float g = world.groundHeight(x, z);
        if (g < -0.9f) return true;                 // глубокая вода
        if (g - player.y > 0.9f) return true;       // слишком крутой подъём
        if (world.hitsTree(x, z, 0.35f)) return true;
        if (world.hitsRock(x, z, 0.3f)) return true;
        if (world.hitsShop(x, z, 0.35f)) return true;
        return car.hits(x, z, 0.35f);
    }

    void fireSawedOff() {
        if (!captured || player.inCar || inventoryOpen || storeOpen || trunkOpen
                || shotgunCooldown > 0f) return;
        shotgunCooldown = 0.42f;
        shotgunFlashTimer = 0.16f;
        hitMarkerTimer = 0f;
        headshotMarkerTimer = 0f;
        emitShotSmoke();

        List<Zombie> targets = world.zombiesNear(player.x, player.z, SHOTGUN_RANGE);
        for (int pellet = 0; pellet < 8; pellet++) {
            float yaw = player.yaw + (combatRandom.nextFloat() - 0.5f) * 0.045f;
            float pitch = player.pitch + (combatRandom.nextFloat() - 0.5f) * 0.045f;
            float cp = (float) Math.cos(pitch);
            float dx = (float) Math.sin(yaw) * cp;
            float dy = (float) Math.sin(pitch);
            float dz = (float) Math.cos(yaw) * cp;
            emitBulletTracer(dx, dy, dz);

            ShotHit zombieHit = findShotHit(targets, dx, dy, dz);
            ShotHit leprechaunHit = findLeprechaunHit(dx, dy, dz);
            ShotHit hit = zombieHit == null || leprechaunHit != null
                    && leprechaunHit.distance < zombieHit.distance ? leprechaunHit : zombieHit;
            if (hit == null) continue;

            if (hit.zombie != null) {
                if (hit.zombie.health <= 0f) continue;
                hitMarkerTimer = 0.18f;
                if (hit.headshot) {
                    headshotMarkerTimer = 0.85f;
                    defeatZombie(hit.zombie, true);
                } else {
                    hit.zombie.health -= 2.3f;
                    if (hit.zombie.health <= 0f) defeatZombie(hit.zombie, false);
                }
            } else if (hit.leprechaun != null && leprechauns.contains(hit.leprechaun)) {
                hitMarkerTimer = 0.18f;
                if (hit.headshot) {
                    headshotMarkerTimer = 0.85f;
                    defeatLeprechaun(hit.leprechaun);
                } else {
                    hit.leprechaun.health -= 2.3f;
                    if (hit.leprechaun.health <= 0f) defeatLeprechaun(hit.leprechaun);
                }
            }
        }
    }

    private void emitBulletTracer(float dx, float dy, float dz) {
        float rightX = (float) Math.cos(camYaw), rightZ = -(float) Math.sin(camYaw);
        float upX = -(float) Math.sin(camYaw) * (float) Math.sin(camPitch);
        float upY = (float) Math.cos(camPitch);
        float upZ = -(float) Math.cos(camYaw) * (float) Math.sin(camPitch);
        float forwardX = (float) Math.sin(camYaw) * (float) Math.cos(camPitch);
        float forwardY = (float) Math.sin(camPitch);
        float forwardZ = (float) Math.cos(camYaw) * (float) Math.cos(camPitch);
        float startX = camX + rightX * SHOTGUN_MUZZLE_RIGHT - upX * SHOTGUN_MUZZLE_DOWN
                + forwardX * SHOTGUN_MUZZLE_FORWARD;
        float startY = camY - upY * SHOTGUN_MUZZLE_DOWN
                + forwardY * SHOTGUN_MUZZLE_FORWARD;
        float startZ = camZ + rightZ * SHOTGUN_MUZZLE_RIGHT - upZ * SHOTGUN_MUZZLE_DOWN
                + forwardZ * SHOTGUN_MUZZLE_FORWARD;
        bulletTracers.add(new BulletTracer(startX, startY, startZ, dx * 48f, dy * 48f, dz * 48f));
    }

    private void emitShotSmoke() {
        float forwardX = (float) Math.sin(camYaw) * (float) Math.cos(camPitch);
        float forwardY = (float) Math.sin(camPitch);
        float forwardZ = (float) Math.cos(camYaw) * (float) Math.cos(camPitch);
        float rightX = (float) Math.cos(camYaw), rightZ = -(float) Math.sin(camYaw);
        float upX = -(float) Math.sin(camYaw) * (float) Math.sin(camPitch);
        float upY = (float) Math.cos(camPitch);
        float upZ = -(float) Math.cos(camYaw) * (float) Math.sin(camPitch);
        float x = camX + forwardX * SHOTGUN_MUZZLE_FORWARD
                + rightX * SHOTGUN_MUZZLE_RIGHT - upX * SHOTGUN_MUZZLE_DOWN;
        float y = camY + forwardY * SHOTGUN_MUZZLE_FORWARD
                - upY * SHOTGUN_MUZZLE_DOWN;
        float z = camZ + forwardZ * SHOTGUN_MUZZLE_FORWARD
                + rightZ * SHOTGUN_MUZZLE_RIGHT - upZ * SHOTGUN_MUZZLE_DOWN;
        for (int i = 0; i < 9; i++) {
            float spread = (combatRandom.nextFloat() - 0.5f) * 0.9f;
            shotSmoke.add(new ShotSmoke(x, y, z,
                    forwardX * (0.35f + combatRandom.nextFloat() * 0.65f) + rightX * spread,
                    0.15f + combatRandom.nextFloat() * 0.40f + upY * 0.15f,
                    forwardZ * (0.35f + combatRandom.nextFloat() * 0.65f) + rightZ * spread,
                    0.50f + combatRandom.nextFloat() * 0.30f));
        }
    }

    private ShotHit findShotHit(List<Zombie> targets, float dx, float dy, float dz) {
        ShotHit best = null;
        float nearest = SHOTGUN_RANGE;
        float horizontalSq = dx * dx + dz * dz;
        for (Zombie zombie : targets) {
            if (zombie.health <= 0f) continue;

            float ox = camX - zombie.x;
            float oy = camY - (zombie.y + 1.60f);
            float oz = camZ - zombie.z;
            float b = ox * dx + oy * dy + oz * dz;
            float c = ox * ox + oy * oy + oz * oz - 0.29f * 0.29f;
            float discriminant = b * b - c;
            if (discriminant >= 0f) {
                float headDistance = -b - (float) Math.sqrt(discriminant);
                if (headDistance > 0f && headDistance < nearest) {
                    nearest = headDistance;
                    best = new ShotHit(zombie, true, headDistance);
                }
            }

            if (horizontalSq < 0.01f) continue;
            float bodyDistance = ((zombie.x - camX) * dx + (zombie.z - camZ) * dz) / horizontalSq;
            if (bodyDistance <= 0f || bodyDistance >= nearest) continue;
            float closestX = camX + dx * bodyDistance;
            float closestZ = camZ + dz * bodyDistance;
            float lateralX = closestX - zombie.x, lateralZ = closestZ - zombie.z;
            float bodyY = camY + dy * bodyDistance;
            if (lateralX * lateralX + lateralZ * lateralZ <= 0.38f * 0.38f
                    && bodyY >= zombie.y + 0.18f && bodyY <= zombie.y + 1.40f) {
                nearest = bodyDistance;
                best = new ShotHit(zombie, false, bodyDistance);
            }
        }
        return best;
    }

    private ShotHit findLeprechaunHit(float dx, float dy, float dz) {
        ShotHit best = null;
        float nearest = SHOTGUN_RANGE;
        float horizontalSq = dx * dx + dz * dz;
        for (Leprechaun leprechaun : leprechauns) {
            float ox = camX - leprechaun.x;
            float oy = camY - (leprechaun.y + 0.76f);
            float oz = camZ - leprechaun.z;
            float b = ox * dx + oy * dy + oz * dz;
            float c = ox * ox + oy * oy + oz * oz - 0.19f * 0.19f;
            float discriminant = b * b - c;
            if (discriminant >= 0f) {
                float headDistance = -b - (float) Math.sqrt(discriminant);
                if (headDistance > 0f && headDistance < nearest) {
                    nearest = headDistance;
                    best = new ShotHit(leprechaun, true, headDistance);
                }
            }

            if (horizontalSq < 0.01f) continue;
            float bodyDistance = ((leprechaun.x - camX) * dx
                    + (leprechaun.z - camZ) * dz) / horizontalSq;
            if (bodyDistance <= 0f || bodyDistance >= nearest) continue;
            float closestX = camX + dx * bodyDistance;
            float closestZ = camZ + dz * bodyDistance;
            float lateralX = closestX - leprechaun.x, lateralZ = closestZ - leprechaun.z;
            float bodyY = camY + dy * bodyDistance;
            if (lateralX * lateralX + lateralZ * lateralZ <= 0.24f * 0.24f
                    && bodyY >= leprechaun.y + 0.12f && bodyY <= leprechaun.y + 0.62f) {
                nearest = bodyDistance;
                best = new ShotHit(leprechaun, false, bodyDistance);
            }
        }
        return best;
    }

    private void defeatZombie(Zombie zombie, boolean headshot) {
        world.removeZombie(zombie);
        combatEffects.add(new CombatEffect(zombie.x, zombie.y + 1.60f, zombie.z, 0.55f));
        boolean droppedSneakers = combatRandom.nextFloat() < 0.10f;
        if (droppedSneakers) world.addItem(ItemType.SNEAKERS, zombie.x, zombie.z, 1, true);
        if (droppedSneakers && headshot) say("Попадание в голову! Выпали кроссовки ($250)", 2f);
        else if (droppedSneakers) say("Зомби повержен! Выпали кроссовки ($250)", 2f);
        else if (headshot) say("Попадание в голову! Зомби повержен.", 2f);
        else say("Зомби повержен.", 2f);
        zombie.health = 0f;
    }

    private void updateZombies(float dt) {
        if (inventoryOpen || storeOpen || trunkOpen) return;
        for (Zombie zombie : world.zombiesNear(player.x, player.z, 36f)) {
            zombie.attackTimer = Math.max(0f, zombie.attackTimer - dt);
            float dx = player.x - zombie.x, dz = player.z - zombie.z;
            float distance = (float) Math.hypot(dx, dz);
            zombie.walkPhase += dt * (distance > 1.45f && distance < 20f ? 7f : 1f);
            if (distance <= 0.001f || distance >= 20f) continue;

            zombie.yaw = (float) Math.atan2(dx, dz);
            if (distance > 1.45f) {
                float speed = Math.min(1.15f, distance - 1.35f);
                float nx = zombie.x + dx / distance * speed * dt;
                float nz = zombie.z + dz / distance * speed * dt;
                float ground = world.groundHeight(nx, nz);
                if (ground > -0.7f && Math.abs(ground - zombie.y) < 0.8f
                        && !world.hitsTree(nx, nz, 0.30f) && !world.hitsRock(nx, nz, 0.28f)
                        && !world.hitsShop(nx, nz, 0.30f)) {
                    world.moveZombie(zombie, nx, ground, nz);
                }
            } else if (!player.inCar && zombie.attackTimer <= 0f) {
                player.health = Math.max(0f, player.health - 8f);
                zombie.attackTimer = 1.4f;
                say("Зомби ударил вас!", 1.1f);
            }
        }
    }

    private void updateLeprechauns(float dt) {
        if (inventoryOpen || storeOpen || trunkOpen) return;
        leprechaunSpawnTimer -= dt;
        while (leprechaunSpawnTimer <= 0f) {
            spawnLeprechaun();
            leprechaunSpawnTimer += LEPRECHAUN_SPAWN_INTERVAL;
        }

        for (Leprechaun leprechaun : leprechauns) {
            float dx = leprechaun.x - player.x, dz = leprechaun.z - player.z;
            float distance = (float) Math.hypot(dx, dz);
            if (distance < 0.01f || distance > 50f) continue;

            leprechaun.yaw = (float) Math.atan2(dx, dz);
            leprechaun.walkPhase += dt * 12f;
            float step = 3.8f * dt;
            float baseAngle = (float) Math.atan2(dx, dz);
            float[] escapeAngles = {baseAngle, baseAngle + 0.75f, baseAngle - 0.75f,
                    baseAngle + 1.5f, baseAngle - 1.5f};
            for (float angle : escapeAngles) {
                float nx = leprechaun.x + (float) Math.sin(angle) * step;
                float nz = leprechaun.z + (float) Math.cos(angle) * step;
                float ground = world.groundHeight(nx, nz);
                if (ground < -0.7f || Math.abs(ground - leprechaun.y) > 0.8f
                        || world.hitsTree(nx, nz, 0.22f) || world.hitsRock(nx, nz, 0.22f)
                        || world.hitsShop(nx, nz, 0.22f) || car.hits(nx, nz, 0.22f)) continue;
                leprechaun.x = nx;
                leprechaun.y = ground;
                leprechaun.z = nz;
                break;
            }
        }
    }

    private void spawnLeprechaun() {
        for (int attempt = 0; attempt < 48; attempt++) {
            float angle = combatRandom.nextFloat() * (float) (Math.PI * 2.0);
            float distance = 9f + combatRandom.nextFloat() * 5f;
            float x = player.x + (float) Math.sin(angle) * distance;
            float z = player.z + (float) Math.cos(angle) * distance;
            float y = world.groundHeight(x, z);
            float slope = Math.abs(world.groundHeight(x + 1f, z) - y)
                    + Math.abs(world.groundHeight(x, z + 1f) - y);
            if (y < 0.7f || slope > 1.3f || world.hitsTree(x, z, 0.3f)
                    || world.hitsRock(x, z, 0.3f) || world.hitsShop(x, z, 0.3f)
                    || car.hits(x, z, 0.4f)) continue;
            leprechauns.add(new Leprechaun(x, y, z));
            say("Чёрный лепрекон появился неподалёку! Догоните его.", 4f);
            return;
        }

        float x = player.x + (float) Math.sin(player.yaw) * 9f;
        float z = player.z + (float) Math.cos(player.yaw) * 9f;
        leprechauns.add(new Leprechaun(x, world.groundHeight(x, z), z));
        say("Чёрный лепрекон появился неподалёку! Догоните его.", 4f);
    }

    private void defeatLeprechaun(Leprechaun leprechaun) {
        if (!leprechauns.remove(leprechaun)) return;
        world.addItem(ItemType.GOLD_INGOT, leprechaun.x, leprechaun.z, 1, true);
        combatEffects.add(new CombatEffect(leprechaun.x, leprechaun.y + 0.7f, leprechaun.z, 0.75f));
        say("Лепрекон повержен! Выпал золотой слиток ($1000)", 3f);
    }

    private void updateCombatEffects(float dt) {
        shotgunCooldown = Math.max(0f, shotgunCooldown - dt);
        shotgunFlashTimer = Math.max(0f, shotgunFlashTimer - dt);
        hitMarkerTimer = Math.max(0f, hitMarkerTimer - dt);
        headshotMarkerTimer = Math.max(0f, headshotMarkerTimer - dt);
        for (int i = combatEffects.size() - 1; i >= 0; i--) {
            CombatEffect effect = combatEffects.get(i);
            effect.life -= dt;
            if (effect.life <= 0f) combatEffects.remove(i);
        }
        for (int i = bulletTracers.size() - 1; i >= 0; i--) {
            BulletTracer tracer = bulletTracers.get(i);
            tracer.life -= dt;
            if (tracer.life <= 0f) {
                bulletTracers.remove(i);
                continue;
            }
            tracer.x += tracer.vx * dt;
            tracer.y += tracer.vy * dt;
            tracer.z += tracer.vz * dt;
        }
        for (int i = shotSmoke.size() - 1; i >= 0; i--) {
            ShotSmoke smoke = shotSmoke.get(i);
            smoke.life -= dt;
            if (smoke.life <= 0f) {
                shotSmoke.remove(i);
                continue;
            }
            smoke.x += smoke.vx * dt;
            smoke.y += smoke.vy * dt;
            smoke.z += smoke.vz * dt;
            smoke.vy = Math.min(0.7f, smoke.vy + dt * 0.20f);
            smoke.size = Math.min(0.24f, smoke.size + dt * 0.28f);
            smoke.vx *= 0.985f;
            smoke.vz *= 0.985f;
        }
    }

    // ------------------------------------------------------------------ вождение

    private void updateDriving(float dt) {
        float thr = 0, st = 0;
        boolean handbrake = false;
        if (!inventoryOpen) {
            thr = (input.isDown(VK_W) ? 1 : 0) - (input.isDown(VK_S) ? 1 : 0);
            st = (input.isDown(VK_D) ? 1 : 0) - (input.isDown(VK_A) ? 1 : 0);
            handbrake = input.isDown(VK_SPACE);
        }
        car.update(dt, thr, st, handbrake, true, world);
        updateMudEmission(dt);
        updateTireSmoke(dt);
        updateSkidMarks(dt);
        updateExhaust(dt);
        if (car.impact > 0f) {
            if (car.impact > 4f) {
                shake = Math.min(0.6f, car.impact * 0.04f);
                say("Удар!", 1.2f);
            }
            car.impact = 0f;
        }
        if (thr > 0 && car.fuel <= 0f) say("Нет топлива! Нужна канистра (F)", 1.5f);
        player.x = car.x;
        player.y = car.y;
        player.z = car.z;
    }

    private void enterCar() {
        player.inCar = true;
        player.vx = player.vz = 0;
        player.pitch = 0;
        lookYaw = 0;
        say("W/S — газ/тормоз, A/D — руль, Пробел — ручник, E — выйти. Мышь — вращать камеру", 4f);
    }

    private void exitCar() {
        float lx = -(float) Math.cos(car.yaw), lz = (float) Math.sin(car.yaw);   // влево от машины
        float[][] tries = {{2.4f, 1}, {-2.4f, 1}, {3.2f, 1}, {-3.2f, 1}};
        float px = car.x + lx * 2.4f, pz = car.z + lz * 2.4f;
        for (float[] t : tries) {
            float tx = car.x + lx * t[0], tz = car.z + lz * t[0];
            if (world.groundHeight(tx, tz) > -0.9f && !world.hitsTree(tx, tz, 0.4f)) {
                px = tx;
                pz = tz;
                break;
            }
        }
        player.inCar = false;
        player.x = px;
        player.z = pz;
        player.y = world.groundHeight(px, pz);
        player.vx = player.vz = player.vy = 0;
        player.yaw = car.yaw + lookYaw;
        player.onGround = true;
    }

    // ------------------------------------------------------------------ взаимодействие и предметы

    private void interact() {
        if (storeOpen) {
            storeOpen = false;
            return;
        }
        if (inventoryOpen) return;
        if (player.inCar) {
            exitCar();
            return;
        }
        if (nearShop(player.x, player.z)) {
            storeOpen = true;
            say("", 0f);
            return;
        }
        if (targetItem != null) {
            pickUp(targetItem);
            return;
        }
        if (Math.hypot(car.x - player.x, car.z - player.z) < INTERACT_CAR_DIST) {
            trunkOpen = true;
            player.vx = player.vz = 0;
        }
    }

    private void pickUp(WorldItem it) {
        int before = it.count;
        int left = inventory.add(it.type, it.count);
        if (left == before) {
            say("Инвентарь полон", 1.5f);
            return;
        }
        if (left > 0) it.count = left;
        else world.removeItem(it);
        String value = it.type.sellValue > 0 ? "  (оценка $" + it.type.sellValue + ")" : "";
        say("+" + (before - left) + " " + it.type.title + value, 1.5f);
    }

    void dropSelected() {
        ItemStack s = inventory.slots[selected];
        if (s == null) return;
        ItemType t = inventory.removeOne(selected);
        float x, z;
        if (player.inCar) {
            x = car.x - (float) Math.cos(car.yaw) * 2.6f;
            z = car.z + (float) Math.sin(car.yaw) * 2.6f;
        } else {
            x = player.x + (float) Math.sin(player.yaw) * 1.6f;
            z = player.z + (float) Math.cos(player.yaw) * 1.6f;
        }
        world.addItem(t, x, z, 1);
        say("Выброшено: " + t.title, 1.2f);
    }

    void useSlot(int slot) {
        ItemStack s = inventory.slots[slot];
        if (s == null) {
            say("Слот пуст", 1f);
            return;
        }
        switch (s.type) {
            case APPLE -> {
                if (player.hunger >= 99f && player.health >= 99f) {
                    say("Вы не голодны", 1.2f);
                    return;
                }
                player.hunger = Math.min(100f, player.hunger + 25f);
                player.health = Math.min(100f, player.health + 5f);
                inventory.removeOne(slot);
                say("Вы съели яблоко", 1.2f);
            }
            case MEDKIT -> {
                if (player.health >= 99f) {
                    say("Здоровье и так полное", 1.2f);
                    return;
                }
                player.health = Math.min(100f, player.health + 50f);
                inventory.removeOne(slot);
                say("Вы использовали аптечку", 1.2f);
            }
            case FUEL -> {
                boolean near = player.inCar || Math.hypot(car.x - player.x, car.z - player.z) < 6f;
                if (!near) {
                    say("Подойдите к машине, чтобы заправить её", 1.8f);
                    return;
                }
                if (car.fuel >= car.model.maxFuel - 5f) {
                    say("Бак почти полон", 1.2f);
                    return;
                }
                car.fuel = Math.min(car.model.maxFuel, car.fuel + 40f);
                inventory.removeOne(slot);
                say("Машина заправлена", 1.5f);
            }
            default -> say(s.type.title + " пока нельзя использовать", 1.5f);
        }
    }

    private void updateTarget() {
        targetItem = null;
        prompt = null;
        if (inventoryOpen || storeOpen || trunkOpen) return;
        if (player.inCar) {
            prompt = "[E] Выйти из машины";
            return;
        }
        if (nearShop(player.x, player.z)) {
            prompt = "[E] Магазин и рулетка";
            return;
        }
        float fx = (float) Math.sin(player.yaw), fz = (float) Math.cos(player.yaw);
        float bestD = Float.MAX_VALUE;
        WorldItem best = null;
        for (WorldItem it : world.itemsNear(player.x, player.z, 3.2f)) {
            if (!it.revealed) continue;
            float dx = it.x - player.x, dz = it.z - player.z;
            float d = (float) Math.hypot(dx, dz);
            if (Math.abs(it.y - player.y) > 2.2f) continue;
            float dot = d > 0.001f ? (dx * fx + dz * fz) / d : 1f;
            if (d > 1.3f && dot < 0.35f) continue;
            if (d < bestD) {
                bestD = d;
                best = it;
            }
        }
        if (best != null) {
            targetItem = best;
            prompt = "[E] Подобрать: " + best.type.title + (best.count > 1 ? " ×" + best.count : "");
        } else if (Math.hypot(car.x - player.x, car.z - player.z) < INTERACT_CAR_DIST) {
            prompt = "[E] Багажник  [V] Сесть в машину";
        }
    }

    private void startDetector() {
        if (inventory.equipment == null || inventory.equipment.type != ItemType.METAL_DETECTOR) {
            say("Металлоискателя нет в снаряжении", 1.5f);
            return;
        }
        if (player.inCar) {
            say("Выйдите из машины, чтобы использовать металлоискатель", 1.5f);
            return;
        }
        detectorTimer = 8f;
        say("Металлоискатель включён", 1.2f);
    }

    void transferStorage(boolean fromTrunk, int from, boolean toTrunk, int to) {
        if (fromTrunk == toTrunk) {
            if (fromTrunk) car.trunk.move(from, to);
            else inventory.move(from, to);
        } else if (fromTrunk) {
            car.trunk.moveTo(inventory, from, to);
        } else {
            inventory.moveTo(car.trunk, from, to);
        }
    }

    void openRoulette() {
        rouletteOpen = true;
        rouletteBetSlot = -1;
        rouletteBetType = null;
        rouletteBetValue = 0;
        rouletteResultNumber = -1;
        rouletteLastPayout = 0;
        rouletteLastWon = false;
        rouletteResultColor = null;
        rouletteSelectedColor = RouletteColor.RED;
    }

    void closeRoulette() {
        if (rouletteSpinning) {
            say("Дождитесь остановки рулетки", 1.5f);
            return;
        }
        rouletteOpen = false;
        rouletteBetSlot = -1;
    }

    void placeRouletteBet(int slot) {
        if (!rouletteOpen || rouletteSpinning || slot < 0 || slot >= inventory.slots.length) return;
        if (rouletteBetSlot == slot) {
            rouletteBetSlot = -1;
            return;
        }
        ItemStack stack = inventory.slots[slot];
        if (stack == null || stack.type.sellValue <= 0) {
            say("Для ставки нужен предмет с ценой продажи", 1.5f);
            return;
        }
        rouletteBetSlot = slot;
        rouletteBetType = null;
        rouletteBetValue = 0;
        rouletteResultNumber = -1;
        rouletteLastPayout = 0;
        rouletteLastWon = false;
        rouletteResultColor = null;
    }

    void chooseRouletteColor(RouletteColor color) {
        if (rouletteOpen && !rouletteSpinning) rouletteSelectedColor = color;
    }

    void startRouletteSpin() {
        if (!rouletteOpen || rouletteSpinning) return;
        if (rouletteBetSlot < 0) {
            say("Сначала выберите предмет для ставки", 1.5f);
            return;
        }
        ItemStack stack = inventory.slots[rouletteBetSlot];
        if (stack == null || stack.type.sellValue <= 0) {
            rouletteBetSlot = -1;
            say("Предмет для ставки больше недоступен", 1.5f);
            return;
        }

        rouletteBetType = inventory.removeOne(rouletteBetSlot);
        rouletteBetValue = rouletteBetType.sellValue;
        rouletteBetSlot = -1;
        int resultPocket = rouletteRandom.nextInt(37);
        rouletteResultNumber = rouletteNumberAtPocket(resultPocket);
        rouletteResultColor = rouletteColorAtPocket(resultPocket);
        rouletteLastPayout = 0;
        rouletteLastWon = false;

        float segment = (float) (Math.PI * 2.0 / 37.0);
        float desiredAngle = -(resultPocket + 0.5f) * segment;
        float offset = (desiredAngle - rouletteAngle) % (float) (Math.PI * 2.0);
        if (offset < 0f) offset += (float) (Math.PI * 2.0);
        rouletteStartAngle = rouletteAngle;
        rouletteTargetAngle = rouletteAngle
                + (6 + rouletteRandom.nextInt(4)) * (float) (Math.PI * 2.0) + offset;
        rouletteSpinTimer = ROULETTE_SPIN_DURATION;
        rouletteSpinning = true;
    }

    private void updateRoulette(float dt) {
        if (!rouletteSpinning) return;
        rouletteSpinTimer = Math.max(0f, rouletteSpinTimer - dt);
        float progress = 1f - rouletteSpinTimer / ROULETTE_SPIN_DURATION;
        float eased = 1f - (float) Math.pow(1f - progress, 3.0);
        rouletteAngle = rouletteStartAngle + (rouletteTargetAngle - rouletteStartAngle) * eased;
        if (rouletteSpinTimer > 0f) return;

        rouletteAngle = rouletteTargetAngle % (float) (Math.PI * 2.0);
        rouletteSpinning = false;
        if (rouletteResultColor == rouletteSelectedColor) {
            int payout = rouletteBetValue * (rouletteResultColor == RouletteColor.GREEN ? 36 : 2);
            cash += payout;
            rouletteLastPayout = payout;
            rouletteLastWon = true;
            say("Рулетка: " + rouletteResultNumber + " · выигрыш $" + payout, 4f);
        } else {
            say("Рулетка: " + rouletteResultNumber + " · ставка проиграла", 4f);
        }
    }

    static int rouletteNumberAtPocket(int pocket) {
        return ROULETTE_NUMBERS[pocket];
    }

    static RouletteColor rouletteColorAtPocket(int pocket) {
        int number = rouletteNumberAtPocket(pocket);
        if (number == 0) return RouletteColor.GREEN;
        boolean red = switch (number) {
            case 1, 3, 5, 7, 9, 12, 14, 16, 18, 19, 21, 23, 25, 27, 30, 32, 34, 36 -> true;
            default -> false;
        };
        return red ? RouletteColor.RED : RouletteColor.BLACK;
    }

    void closeTrunk() {
        trunkOpen = false;
        dragFrom = -1;
        dragFromTrunk = false;
    }

    private void updateMudEmission(float dt) {
        boolean inMud = !World.nearRoad(car.x, car.z, 4.7f) && world.isForest(car.x, car.z);
        if (!inMud || Math.abs(car.speed) < 1.8f) {
            mudEmitTimer = 0f;
            return;
        }
        mudEmitTimer -= dt;
        while (mudEmitTimer <= 0f) {
            for (int side : new int[]{-1, 1}) {
                float localX = side * car.model.wheelTrackX;
                float px = car.wx(localX, 0.02f, car.model.rearAxleZ);
                float pz = car.wz(localX, 0.02f, car.model.rearAxleZ);
                float ground = world.groundHeight(px, pz);
                float forwardX = (float) Math.sin(car.yaw), forwardZ = (float) Math.cos(car.yaw);
                float spreadX = (mudRandom.nextFloat() - 0.5f) * 2.0f;
                float spreadZ = (mudRandom.nextFloat() - 0.5f) * 2.0f;
                int shade = mudRandom.nextBoolean() ? 0x59412F : 0x75543A;
                mudParticles.add(new MudParticle(px, ground + 0.12f, pz,
                        forwardX * car.speed * 0.16f + spreadX, 0.65f + mudRandom.nextFloat() * 1.3f,
                        forwardZ * car.speed * 0.16f + spreadZ,
                        0.45f + mudRandom.nextFloat() * 0.45f,
                        0.08f + mudRandom.nextFloat() * 0.12f, shade));
            }
            mudEmitTimer += 0.09f;
        }
    }

    /** Следы покрышек при заносе и блокировке задних колёс. */
    private void updateSkidMarks(float dt) {
        boolean sliding = Math.abs(car.speed) > 2.5f
                && (Math.abs(car.lateralSpeed) > 2.2f
                || (car.handbrake && Math.abs(car.speed) > 2.5f));
        boolean onRoad = World.nearRoad(car.x, car.z, 4.7f);
        for (int side = -1; side <= 1; side += 2) {
            int index = side < 0 ? 0 : 1;
            float localX = side * car.model.wheelTrackX;
            float px = car.wx(localX, 0.03f, car.model.rearAxleZ);
            float pz = car.wz(localX, 0.03f, car.model.rearAxleZ);
            if (!sliding) {
                skidActive[index] = false;
                continue;
            }
            if (!skidActive[index]) {
                skidActive[index] = true;
                skidLastX[index] = px;
                skidLastZ[index] = pz;
                continue;
            }
            float dx = px - skidLastX[index], dz = pz - skidLastZ[index];
            float d2 = dx * dx + dz * dz;
            if (d2 > 0.0004f) {
                if (d2 < 4f) {
                    skidMarks.add(new SkidMark(skidLastX[index], skidLastZ[index], px, pz,
                            onRoad ? 0.12f : 0.16f, onRoad));
                    while (skidMarks.size() > 600) skidMarks.remove(0);
                }
                skidLastX[index] = px;
                skidLastZ[index] = pz;
            }
        }
        for (int i = skidMarks.size() - 1; i >= 0; i--) {
            SkidMark mark = skidMarks.get(i);
            mark.life -= dt;
            if (mark.life <= 0f) skidMarks.remove(i);
        }
    }

    /** Дым из-под колёс при заносе/ручнике, пыль на грунте. */
    private void updateTireSmoke(float dt) {
        boolean onRoad = World.nearRoad(car.x, car.z, 4.7f);
        float speed = Math.abs(car.speed);
        boolean skidding = Math.abs(car.lateralSpeed) > 2.2f
                || (car.handbrake && speed > 3.5f);
        float force = skidding ? Math.max(0.42f, car.drift) : 0f;
        if (force <= 0.03f || speed < 2f || smokeParticles.size() > 110) {
            smokeEmitTimer = Math.min(smokeEmitTimer, 0.02f);
            return;
        }
        smokeEmitTimer -= dt;
        float interval = 0.08f / Math.max(0.5f, Math.min(1f, force));
        while (smokeEmitTimer <= 0f) {
            smokeEmitTimer += interval;
            for (int side : new int[]{-1, 1}) {
                float localX = side * car.model.wheelTrackX;
                float px = car.wx(localX, 0.06f, car.model.rearAxleZ);
                float py = car.wy(localX, 0.06f, car.model.rearAxleZ);
                float pz = car.wz(localX, 0.06f, car.model.rearAxleZ);
                float vx = car.worldVx * 0.10f + (mudRandom.nextFloat() - 0.5f) * 1.4f;
                float vy = 0.65f + mudRandom.nextFloat() * 0.9f;
                float vz = car.worldVz * 0.10f + (mudRandom.nextFloat() - 0.5f) * 1.4f;
                float life = 0.65f + mudRandom.nextFloat() * 0.45f;
                float size0 = 0.12f + mudRandom.nextFloat() * 0.07f;
                float size1 = 0.62f + mudRandom.nextFloat() * 0.42f;
                float alpha = (onRoad ? 0.46f : 0.38f) + mudRandom.nextFloat() * 0.14f;
                int color = onRoad ? 0xE7E4DD : 0xD6C6AA;
                addSmoke(px, py, pz, vx, vy, vz, life, size0, size1, alpha, color, 1.7f);
            }
        }
    }

    /** Лёгкий выхлоп из-под задней части машины. */
    private void updateExhaust(float dt) {
        if (!car.engineOn) {
            exhaustTimer = 0.12f;
            return;
        }
        exhaustTimer -= dt;
        while (exhaustTimer <= 0f) {
            exhaustTimer += 0.11f;
            float localX = 0.42f;
            float localZ = car.model.rearAxleZ - 0.45f;
            float px = car.wx(localX, 0.24f, localZ);
            float py = car.wy(localX, 0.24f, localZ);
            float pz = car.wz(localX, 0.24f, localZ);
            float vx = car.worldVx * 0.25f + (mudRandom.nextFloat() - 0.5f) * 0.25f;
            float vy = 0.28f + mudRandom.nextFloat() * 0.30f;
            float vz = car.worldVz * 0.25f + (mudRandom.nextFloat() - 0.5f) * 0.25f;
            addSmoke(px, py, pz, vx, vy, vz, 0.55f + mudRandom.nextFloat() * 0.35f,
                    0.05f, 0.34f + mudRandom.nextFloat() * 0.10f,
                    0.16f, 0x9A9C9C, 2.2f);
        }
    }

    private void addSmoke(float x, float y, float z, float vx, float vy, float vz,
                          float life, float size0, float size1, float alpha0, int color, float drag) {
        smokeParticles.add(new SmokeParticle(x, y, z, vx, vy, vz,
                life, size0, size1, alpha0, color, drag));
    }

    private void updateSmokeParticles(float dt) {
        for (int i = smokeParticles.size() - 1; i >= 0; i--) {
            SmokeParticle p = smokeParticles.get(i);
            p.life -= dt;
            if (p.life <= 0f) {
                smokeParticles.remove(i);
                continue;
            }
            p.x += p.vx * dt;
            p.y += p.vy * dt;
            p.z += p.vz * dt;
            float damp = Math.max(0f, 1f - p.drag * dt);
            p.vx *= damp;
            p.vz *= damp;
            p.vy += 0.42f * dt;
            p.vy *= Math.max(0f, 1f - 0.7f * dt);
        }
        while (smokeParticles.size() > 130) smokeParticles.remove(0);
    }

    private void updateMudParticles(float dt) {
        for (int i = mudParticles.size() - 1; i >= 0; i--) {
            MudParticle p = mudParticles.get(i);
            p.life -= dt;
            if (p.life <= 0f) {
                mudParticles.remove(i);
                continue;
            }
            p.x += p.vx * dt;
            p.y += p.vy * dt;
            p.z += p.vz * dt;
            p.vy -= 3.2f * dt;
            float ground = world.groundHeight(p.x, p.z) + 0.035f;
            if (p.y < ground) {
                p.y = ground;
                p.vx *= 0.45f;
                p.vy = 0f;
                p.vz *= 0.45f;
                p.life = Math.min(p.life, 0.12f);
            }
        }
    }

    private void updateDetector(float dt) {
        detectorTarget = null;
        detectorStrength = 0f;
        detectorDistance = 0;
        if (player.inCar || detectorTimer <= 0f) return;
        detectorTimer = Math.max(0f, detectorTimer - dt);

        float maxDistance = 38f;
        float bestDistance = maxDistance;
        for (WorldItem it : world.itemsNear(player.x, player.z, maxDistance)) {
            if (!it.type.detectorFind) continue;
            float distance = (float) Math.hypot(it.x - player.x, it.z - player.z);
            if (distance < bestDistance) {
                bestDistance = distance;
                detectorTarget = it;
            }
        }
        if (detectorTarget != null) {
            detectorDistance = Math.round(bestDistance);
            detectorStrength = (float) Math.pow(clamp(1f - bestDistance / maxDistance, 0f, 1f), 1.7f);
            if (bestDistance <= 2.8f) detectorTarget.revealed = true;
        }
    }

    private void sellFinds() {
        int total = 0;
        int count = 0;
        for (int i = 0; i < inventory.slots.length; i++) {
            ItemStack stack = inventory.slots[i];
            if (stack == null || stack.type.sellValue <= 0) continue;
            total += stack.count * stack.type.sellValue;
            count += stack.count;
            inventory.slots[i] = null;
        }
        cash += total;
        say(total > 0 ? "Продано находок: " + count + "  +$" + total : "Нет ценных находок для продажи", 2f);
    }

    private void buyNextVehicle() {
        VehicleModel next = car.model.next();
        if (next == null) {
            say("У вас уже лучшая машина", 2f);
        } else if (cash < next.price) {
            say("Не хватает $" + (next.price - cash) + " на " + next.title, 2f);
        } else {
            cash -= next.price;
            car.upgradeTo(next);
            car.x = World.SHOP_X + 8f;
            car.z = World.SHOP_Z + 7f;
            car.alignToGround(world, 1f);
            say("Куплена машина: " + next.title, 2f);
        }
    }

    private static boolean nearShop(float x, float z) {
        return Math.hypot(x - World.SHOP_X, z - World.SHOP_Z) < 7f;
    }

    // ------------------------------------------------------------------ выживание и камера

    private void updateSurvival(float dt) {
        player.hunger = Math.max(0f, player.hunger - dt * 0.22f);
        if (player.hunger <= 0f) player.health -= dt * 1.5f;
        else if (player.hunger > 60f && player.health < 100f) player.health = Math.min(100f, player.health + dt * 0.8f);
        if (player.health <= 0f) respawn();
    }

    private void respawn() {
        if (player.inCar) exitCar();
        player.x = 0;
        player.z = 0;
        player.y = world.groundHeight(0, 0);
        player.health = 60f;
        player.hunger = 50f;
        say("Вы потеряли сознание от голода и очнулись на поляне", 4f);
    }

    private void updateCamera() {
        if (player.inCar) {
            camYaw = car.yaw + lookYaw;
            camPitch = clamp(player.pitch - 0.25f, -0.8f, 0.3f);
            float horizontalDistance = 6f * (float) Math.cos(camPitch);
            camX = car.x - (float) Math.sin(camYaw) * horizontalDistance;
            camY = car.y + 1.2f - 6f * (float) Math.sin(camPitch);
            camZ = car.z - (float) Math.cos(camYaw) * horizontalDistance;
        } else {
            camX = player.x;
            camY = player.y + Player.EYE_HEIGHT;
            camZ = player.z;
            camYaw = player.yaw;
            camPitch = player.pitch;
        }
        if (shake > 0f) {
            camY += (float) Math.sin(time * 60f) * shake * 0.12f;
            shake = Math.max(0f, shake - 0.016f);
        }
    }

    void say(String text, float seconds) {
        message = text;
        messageTimer = seconds;
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
