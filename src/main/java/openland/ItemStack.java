package openland;

final class ItemStack {
    final ItemType type;
    int count;

    ItemStack(ItemType type, int count) {
        this.type = type;
        this.count = count;
    }
}
