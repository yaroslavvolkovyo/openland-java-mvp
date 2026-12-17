package openland;

/** Аркадная машина: скорость, руление по велосипедной модели, топливо, наклон по рельефу. */
final class Car {
    static final float WHEELBASE = 2.6f;

    float x, y, z;
    float yaw, pitch, roll;
    float speed;          // м/с, >0 — вперёд
    float lateralSpeed;   // боковая скорость (занос), м/с
    float drift;          // 0..1 — сила заноса для дыма и эффектов
    float steer;          // угол руля, рад, >0 — вправо
    float wheelRotation;
    float fuel;
    float impact;         // скорость последнего удара (сбрасывается игрой)
    boolean engineOn;
    boolean handbrake;
    float worldVx, worldVz;   // полная скорость в мировых координатах
    VehicleModel model;
    final Inventory trunk = new Inventory(20);
    final float[] R = new float[9];

    Car(float x, float z, float yaw) {
        this(x, z, yaw, VehicleModel.MINICAB);
    }

    Car(float x, float z, float yaw, VehicleModel model) {
        this.x = x;
        this.z = z;
        this.yaw = yaw;
        this.model = model;
        this.fuel = Math.min(70f, model.maxFuel);
    }

    void upgradeTo(VehicleModel nextModel) {
        model = nextModel;
        speed = 0;
        lateralSpeed = 0;
        drift = 0;
        worldVx = 0;
        worldVz = 0;
        steer = 0;
        fuel = model.maxFuel;
    }

    float wx(float lx, float ly, float lz) {
        return x + R[0] * lx + R[1] * ly + R[2] * lz;
    }

    float wy(float lx, float ly, float lz) {
        return y + R[3] * lx + R[4] * ly + R[5] * lz;
    }

    float wz(float lx, float ly, float lz) {
        return z + R[6] * lx + R[7] * ly + R[8] * lz;
    }

    /** Попадает ли круг (px, pz, r) в корпус машины. */
    boolean hits(float px, float pz, float r) {
        float sy = (float) Math.sin(yaw), cy = (float) Math.cos(yaw);
        float rr = (model.halfWidth + r) * (model.halfWidth + r);
        for (float lz = -1.4f; lz <= 1.41f; lz += 1.4f) {
            float dx = x + sy * lz - px, dz = z + cy * lz - pz;
            if (dx * dx + dz * dz < rr) return true;
        }
        return false;
    }

    void alignToGround(World w, float k) {
        float sy = (float) Math.sin(yaw), cy = (float) Math.cos(yaw);
        float rx = cy, rz = -sy;
        float fx = x + sy * 1.3f, fz = z + cy * 1.3f;
        float bx = x - sy * 1.3f, bz = z - cy * 1.3f;
        float hFL = w.groundHeight(fx - rx * 0.95f, fz - rz * 0.95f);
        float hFR = w.groundHeight(fx + rx * 0.95f, fz + rz * 0.95f);
        float hBL = w.groundHeight(bx - rx * 0.95f, bz - rz * 0.95f);
        float hBR = w.groundHeight(bx + rx * 0.95f, bz + rz * 0.95f);
        float tgtY = (hFL + hFR + hBL + hBR) / 4f;
        float tgtPitch = (float) Math.atan2((hFL + hFR) / 2f - (hBL + hBR) / 2f, WHEELBASE);
        float tgtRoll = (float) Math.atan2((hFR + hBR) / 2f - (hFL + hBL) / 2f, 1.9f);
        y += (tgtY - y) * Math.min(1f, k * 1.5f);
        pitch += (tgtPitch - pitch) * Math.min(1f, k);
        roll += (tgtRoll - roll) * Math.min(1f, k);
        Mat.rot(yaw, pitch, roll, R);
    }

    private boolean blocked(World w) {
        float sy = (float) Math.sin(yaw), cy = (float) Math.cos(yaw);
        for (float lz = -1.4f; lz <= 1.41f; lz += 1.4f) {
            float px = x + sy * lz, pz = z + cy * lz;
            if (w.hitsTree(px, pz, 1.0f)) return true;
            if (w.hitsRock(px, pz, 0.7f)) return true;
            if (w.groundHeight(px, pz) < -0.7f) return true;
        }
        if (w.hitsShop(x, z, 2.2f)) return true;
        float fx = x + sy * 2.2f, fz = z + cy * 2.2f;
        return w.groundHeight(fx, fz) - y > 1.3f;
    }

    void update(float dt, float throttle, float steerIn, boolean handbrakeIn, boolean driven, World w) {
        boolean hasFuel = fuel > 0f;
        engineOn = driven && hasFuel;
        boolean onRoad = World.nearRoad(x, z, 4.7f);
        boolean inForest = !onRoad && w.isForest(x, z);
        float surfaceFactor = onRoad ? 1f
                : inForest ? model.forestSpeedFactor : model.offRoadSpeedFactor;
        float maxForward = model.maxForward * surfaceFactor;
        float maxReverse = model.maxReverse * surfaceFactor;

        float sy = (float) Math.sin(yaw), cy = (float) Math.cos(yaw);
        float fwd = worldVx * sy + worldVz * cy;
        float side = worldVx * cy - worldVz * sy;

        if (driven) {
            if (throttle > 0.01f) {
                if (fwd < -0.5f) fwd += 24f * dt;
                else if (hasFuel && fwd < maxForward) fwd += model.acceleration * throttle * dt
                        * Math.max(0.05f, 1f - fwd / maxForward);
            } else if (throttle < -0.01f) {
                if (fwd > 0.5f) fwd -= 24f * dt;
                else if (hasFuel && fwd > -maxReverse) {
                    fwd -= 8f * dt * Math.max(0.05f, 1f + fwd / maxReverse);
                }
            }
            if (handbrakeIn) {
                // задние колёса блокируются: машина не встаёт колом, а уходит в скольжение
                fwd -= Math.signum(fwd) * Math.min(Math.abs(fwd), 6.5f * dt);
            }
        } else {
            fwd -= Math.signum(fwd) * Math.min(Math.abs(fwd), 30f * dt);
            steerIn = 0f;
        }
        this.handbrake = driven && handbrakeIn && (Math.abs(fwd) > 1.2f || Math.abs(steer) > 0.08f);

        fwd -= fwd * 0.12f * dt;
        float rolling = 1.5f * dt;
        if (Math.abs(fwd) < rolling) fwd = 0f;
        else fwd -= Math.signum(fwd) * rolling;

        // уклон: в гору тормозит, с горы разгоняет
        float hF = w.groundHeight(x + sy * 1.3f, z + cy * 1.3f);
        float hB = w.groundHeight(x - sy * 1.3f, z - cy * 1.3f);
        fwd -= 9.8f * 0.7f * ((hF - hB) / WHEELBASE) * dt;
        float speedLimit = fwd < 0f ? maxReverse : maxForward;
        if (Math.abs(fwd) > speedLimit) {
            float deceleration = (inForest ? 18f : 8f) * dt;
            fwd = Math.signum(fwd) * Math.max(speedLimit, Math.abs(fwd) - deceleration);
        }

        // скорость в мире пока «отстаёт» от нового направления — это и есть занос
        worldVx = sy * fwd + cy * side;
        worldVz = cy * fwd - sy * side;

        float maxSteer = 0.55f / (1f + Math.abs(fwd) * 0.07f);
        steer += (steerIn * maxSteer - steer) * Math.min(1f, dt * 7f);
        float turnGain = handbrakeIn ? 1.45f : 1f;
        yaw += fwd * (float) Math.tan(steer) / WHEELBASE * dt * turnGain;

        sy = (float) Math.sin(yaw);
        cy = (float) Math.cos(yaw);
        float newFwd = worldVx * sy + worldVz * cy;
        float newSide = worldVx * cy - worldVz * sy;

        // нормальные шины держат траекторию, ручник отпускает заднюю ось
        float grip = handbrakeIn ? 3.2f : 26f;
        newSide *= Math.max(0f, 1f - grip * dt);
        // боковое трение немного съедает скорость
        newFwd -= Math.abs(newSide) * 0.16f * dt;

        worldVx = sy * newFwd + cy * newSide;
        worldVz = cy * newFwd - sy * newSide;
        speed = newFwd;
        lateralSpeed = newSide;
        float driftTarget = Math.max(0f, Math.min(1f, (Math.abs(newSide) - 0.8f) / 4.2f));
        if (handbrakeIn) driftTarget = Math.max(driftTarget, Math.min(1f, Math.abs(fwd) / 14f) * 0.55f);
        drift += (driftTarget - drift) * Math.min(1f, dt * 7f);

        float ox = x, oz = z;
        x += worldVx * dt;
        z += worldVz * dt;
        if (blocked(w)) {
            x = ox;
            z = oz;
            float impactSpeed = (float) Math.hypot(worldVx, worldVz);
            if (impactSpeed > 1.5f) impact = impactSpeed;
            worldVx = -worldVx * 0.3f;
            worldVz = -worldVz * 0.3f;
            sy = (float) Math.sin(yaw);
            cy = (float) Math.cos(yaw);
            speed = worldVx * sy + worldVz * cy;
            lateralSpeed = worldVx * cy - worldVz * sy;
            drift *= 0.4f;
        }
        float distance = (x - ox) * sy + (z - oz) * cy;
        float spinFactor = handbrakeIn ? 0.15f : 1f;
        wheelRotation = (wheelRotation + distance / 0.35f * spinFactor) % ((float) (Math.PI * 2.0));

        if (engineOn) {
            fuel -= (0.08f + Math.abs(throttle) * 0.22f + Math.abs(speed) * 0.005f) * dt;
            if (fuel < 0f) fuel = 0f;
        }
        alignToGround(w, Math.min(1f, dt * 8f));
    }
}
