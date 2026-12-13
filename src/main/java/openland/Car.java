package openland;

/** Аркадная машина: скорость, руление по велосипедной модели, топливо, наклон по рельефу. */
final class Car {
    static final float WHEELBASE = 2.6f;

    float x, y, z;
    float yaw, pitch, roll;
    float speed;          // м/с, >0 — вперёд
    float steer;          // угол руля, рад, >0 — вправо
    float wheelRotation;
    float fuel;
    float impact;         // скорость последнего удара (сбрасывается игрой)
    boolean engineOn;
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

    void update(float dt, float throttle, float steerIn, boolean handbrake, boolean driven, World w) {
        boolean hasFuel = fuel > 0f;
        engineOn = driven && hasFuel;
        boolean onRoad = World.nearRoad(x, z, 4.7f);
        boolean inForest = !onRoad && w.isForest(x, z);
        float surfaceFactor = onRoad ? 1f
                : inForest ? model.forestSpeedFactor : model.offRoadSpeedFactor;
        float maxForward = model.maxForward * surfaceFactor;
        float maxReverse = model.maxReverse * surfaceFactor;

        if (driven) {
            if (throttle > 0.01f) {
                if (speed < -0.5f) speed += 24f * dt;
                else if (hasFuel && speed < maxForward) speed += model.acceleration * throttle * dt
                        * Math.max(0.05f, 1f - speed / maxForward);
            } else if (throttle < -0.01f) {
                if (speed > 0.5f) speed -= 24f * dt;
                else if (hasFuel && speed > -maxReverse) {
                    speed -= 8f * dt * Math.max(0.05f, 1f + speed / maxReverse);
                }
            }
            if (handbrake) speed -= Math.signum(speed) * Math.min(Math.abs(speed), 28f * dt);
        } else {
            speed -= Math.signum(speed) * Math.min(Math.abs(speed), 30f * dt);
            steerIn = 0f;
        }

        speed -= speed * 0.12f * dt;
        float rolling = 1.5f * dt;
        if (Math.abs(speed) < rolling) speed = 0f;
        else speed -= Math.signum(speed) * rolling;

        // уклон: в гору тормозит, с горы разгоняет
        float sy = (float) Math.sin(yaw), cy = (float) Math.cos(yaw);
        float hF = w.groundHeight(x + sy * 1.3f, z + cy * 1.3f);
        float hB = w.groundHeight(x - sy * 1.3f, z - cy * 1.3f);
        speed -= 9.8f * 0.7f * ((hF - hB) / WHEELBASE) * dt;
        float speedLimit = speed < 0f ? maxReverse : maxForward;
        if (Math.abs(speed) > speedLimit) {
            float deceleration = (inForest ? 18f : 8f) * dt;
            speed = Math.signum(speed) * Math.max(speedLimit, Math.abs(speed) - deceleration);
        }

        float maxSteer = 0.55f / (1f + Math.abs(speed) * 0.07f);
        steer += (steerIn * maxSteer - steer) * Math.min(1f, dt * 7f);
        yaw += speed * (float) Math.tan(steer) / WHEELBASE * dt;

        float ox = x, oz = z;
        sy = (float) Math.sin(yaw);
        cy = (float) Math.cos(yaw);
        x += sy * speed * dt;
        z += cy * speed * dt;
        if (blocked(w)) {
            x = ox;
            z = oz;
            if (Math.abs(speed) > 1.5f) impact = Math.abs(speed);
            speed = -speed * 0.3f;
        }
        float distance = (x - ox) * sy + (z - oz) * cy;
        wheelRotation = (wheelRotation + distance / 0.35f) % ((float) (Math.PI * 2.0));

        if (engineOn) {
            fuel -= (0.08f + Math.abs(throttle) * 0.22f + Math.abs(speed) * 0.005f) * dt;
            if (fuel < 0f) fuel = 0f;
        }
        alignToGround(w, Math.min(1f, dt * 8f));
    }
}
