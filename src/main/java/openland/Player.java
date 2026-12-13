package openland;

final class Player {
    float x, y, z;       // y — высота ног
    float vx, vy, vz;
    float yaw, pitch;
    boolean onGround = true;
    boolean inCar;
    float health = 100f;
    float hunger = 100f;

    static final float EYE_HEIGHT = 1.7f;
}
