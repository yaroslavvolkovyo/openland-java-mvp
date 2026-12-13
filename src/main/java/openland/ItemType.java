package openland;

/** Типы предметов, которые можно подобрать и положить в инвентарь. */
enum ItemType {
    APPLE("Яблоко", 0xD8352A, 10, 0.18f, 0.18f, 30, 0, false),
    WOOD("Дрова", 0x8B5A2B, 20, 0.30f, 0.15f, 25, 0, false),
    STONE("Камень", 0x8A8F98, 20, 0.22f, 0.20f, 20, 0, false),
    SCRAP("Металлолом", 0xB4BCC8, 20, 0.24f, 0.14f, 10, 8, false),
    MEDKIT("Аптечка", 0xF4F4F4, 5, 0.26f, 0.16f, 6, 0, false),
    FUEL("Канистра", 0xE8731A, 3, 0.20f, 0.30f, 9, 0, false),
    METAL_DETECTOR("Металлоискатель", 0x91ABB1, 1, 0.28f, 0.18f, 0, 0, false),
    OLD_COIN("Старая монета", 0xE7B84C, 20, 0.14f, 0.08f, 0, 35, true),
    SILVER_RING("Серебряное кольцо", 0xD9E1E8, 10, 0.13f, 0.10f, 0, 120, true),
    ANCIENT_RELIC("Древний артефакт", 0xA98AE8, 5, 0.18f, 0.15f, 0, 420, true),
    SNEAKERS("Кроссовки", 0xF2E8D8, 1, 0.32f, 0.12f, 0, 250, true),
    GOLD_INGOT("Золотой слиток", 0xF0BD35, 1, 0.25f, 0.12f, 0, 1000, true);

    final String title;
    final int color;
    final int maxStack;
    final float halfW;
    final float halfH;
    final int spawnWeight;
    final int sellValue;
    final boolean detectorFind;

    ItemType(String title, int color, int maxStack, float halfW, float halfH, int spawnWeight,
             int sellValue, boolean detectorFind) {
        this.title = title;
        this.color = color;
        this.maxStack = maxStack;
        this.halfW = halfW;
        this.halfH = halfH;
        this.spawnWeight = spawnWeight;
        this.sellValue = sellValue;
        this.detectorFind = detectorFind;
    }

    static ItemType randomWeighted(float r01) {
        int total = 0;
        for (ItemType t : values()) total += t.spawnWeight;
        float r = r01 * total;
        for (ItemType t : values()) {
            r -= t.spawnWeight;
            if (r < 0) return t;
        }
        return APPLE;
    }
}
