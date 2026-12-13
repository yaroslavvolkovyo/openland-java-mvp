package openland;

/** Предмет, лежащий в мире. */
final class WorldItem {
    final ItemType type;
    final float x, y, z;
    int count;
    final float phase;
    boolean revealed;

    WorldItem(ItemType type, float x, float y, float z, int count) {
        this(type, x, y, z, count, !type.detectorFind);
    }

    WorldItem(ItemType type, float x, float y, float z, int count, boolean revealed) {
        this.type = type;
        this.x = x;
        this.y = y;
        this.z = z;
        this.count = count;
        this.revealed = revealed;
        this.phase = Noise.rand01(Noise.hash((int) (x * 10), (int) (z * 10), 5)) * 6.28f;
    }
}
