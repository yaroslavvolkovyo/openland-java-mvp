package openland;

enum VehicleModel {
    MINICAB("Mitsubishi Minicab", 0, 27f, 8f, 70f, 17f, 0xB0A48C, 0.9f, 0.35f, 0.48f, 0.18f,
            0.88f, 1.52f, -0.99f, 0.32f, 0.14f),
    JEEP("Jeep", 650, 32f, 9f, 95f, 19f, 0x4A4A3F, 1.0f, 0.39f, 0.78f, 0.52f,
            0.86f, 1.373f, -1.069f, 0.30f, 0.11f),
    OFFROAD("Внедорожник", 1700, 38f, 11f, 120f, 22f, 0x6E2A1E, 1.05f, 0.44f, 0.96f, 0.80f,
            1.13f, 1.30f, -1.30f, 0.44f, 0.16f);

    final String title;
    final int price;
    final float maxForward;
    final float maxReverse;
    final float maxFuel;
    final float acceleration;
    final int color;
    final float halfWidth;
    final float wheelRadius;
    final float offRoadSpeedFactor;
    final float forestSpeedFactor;
    // геометрия колёс для отрисовки и дыма
    final float wheelTrackX;        // половина колеи
    final float frontAxleZ;
    final float rearAxleZ;
    final float visualWheelRadius;
    final float visualWheelWidth;   // полуширина шины

    VehicleModel(String title, int price, float maxForward, float maxReverse, float maxFuel,
                 float acceleration, int color, float halfWidth, float wheelRadius,
                 float offRoadSpeedFactor, float forestSpeedFactor,
                 float wheelTrackX, float frontAxleZ, float rearAxleZ,
                 float visualWheelRadius, float visualWheelWidth) {
        this.title = title;
        this.price = price;
        this.maxForward = maxForward;
        this.maxReverse = maxReverse;
        this.maxFuel = maxFuel;
        this.acceleration = acceleration;
        this.color = color;
        this.halfWidth = halfWidth;
        this.wheelRadius = wheelRadius;
        this.offRoadSpeedFactor = offRoadSpeedFactor;
        this.forestSpeedFactor = forestSpeedFactor;
        this.wheelTrackX = wheelTrackX;
        this.frontAxleZ = frontAxleZ;
        this.rearAxleZ = rearAxleZ;
        this.visualWheelRadius = visualWheelRadius;
        this.visualWheelWidth = visualWheelWidth;
    }

    VehicleModel next() {
        int next = ordinal() + 1;
        return next < values().length ? values()[next] : null;
    }
}
