package openland;

enum VehicleModel {
    MINICAB("Mitsubishi Minicab", 0, 27f, 8f, 70f, 17f, 0xD8D8D2, 0.9f, 0.35f, 0.48f, 0.18f),
    JEEP("Jeep", 650, 32f, 9f, 95f, 19f, 0x58634F, 1.0f, 0.39f, 0.78f, 0.52f),
    OFFROAD("Внедорожник", 1700, 38f, 11f, 120f, 22f, 0x4D8560, 1.05f, 0.44f, 0.96f, 0.80f);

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

    VehicleModel(String title, int price, float maxForward, float maxReverse, float maxFuel,
                 float acceleration, int color, float halfWidth, float wheelRadius,
                 float offRoadSpeedFactor, float forestSpeedFactor) {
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
    }

    VehicleModel next() {
        int next = ordinal() + 1;
        return next < values().length ? values()[next] : null;
    }
}
