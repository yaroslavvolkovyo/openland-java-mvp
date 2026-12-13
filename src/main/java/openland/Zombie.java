package openland;

final class Zombie {
    float x, y, z;
    float yaw;
    float health = 18f;
    float attackTimer;
    float walkPhase;

    Zombie(float x, float y, float z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }
}
