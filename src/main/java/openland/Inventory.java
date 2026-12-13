package openland;

/** Слотовое хранилище со стеками и ограничением вместимости. */
final class Inventory {
    final ItemStack[] slots;
    final int maxUnits;
    ItemStack equipment;

    Inventory(int size) {
        this(size, Integer.MAX_VALUE);
    }

    Inventory(int size, int maxUnits) {
        slots = new ItemStack[size];
        this.maxUnits = maxUnits;
    }

    /** Добавляет предметы, возвращает сколько не поместилось. */
    int add(ItemType type, int count) {
        int allowed = Math.min(count, Math.max(0, maxUnits - totalUnits()));
        int remaining = allowed;
        for (ItemStack s : slots) {
            if (remaining == 0) break;
            if (s != null && s.type == type && s.count < type.maxStack) {
                int put = Math.min(remaining, type.maxStack - s.count);
                s.count += put;
                remaining -= put;
            }
        }
        for (int i = 0; i < slots.length && remaining > 0; i++) {
            if (slots[i] == null) {
                int put = Math.min(remaining, type.maxStack);
                slots[i] = new ItemStack(type, put);
                remaining -= put;
            }
        }
        return count - allowed + remaining;
    }

    int totalUnits() {
        int total = 0;
        for (ItemStack stack : slots) if (stack != null) total += stack.count;
        return total;
    }

    int moveTo(Inventory target, int from, int to) {
        if (target == this) {
            move(from, to);
            return 0;
        }
        ItemStack source = slots[from];
        if (source == null) return 0;
        ItemStack destination = target.slots[to];
        if (destination == null || destination.type == source.type) {
            int space = Math.max(0, target.maxUnits - target.totalUnits());
            if (destination != null) space = Math.min(space, source.type.maxStack - destination.count);
            else space = Math.min(space, source.type.maxStack);
            int moved = Math.min(source.count, space);
            if (moved == 0) return 0;
            if (destination == null) target.slots[to] = new ItemStack(source.type, moved);
            else destination.count += moved;
            source.count -= moved;
            if (source.count == 0) slots[from] = null;
            return moved;
        }
        int targetAfterSwap = target.totalUnits() - destination.count + source.count;
        int sourceAfterSwap = totalUnits() - source.count + destination.count;
        if (targetAfterSwap > target.maxUnits || sourceAfterSwap > maxUnits) return 0;
        target.slots[to] = source;
        slots[from] = destination;
        return source.count;
    }

    /** Убирает один предмет из слота. Возвращает убранный тип или null. */
    ItemType removeOne(int slot) {
        ItemStack s = slots[slot];
        if (s == null) return null;
        ItemType t = s.type;
        if (--s.count <= 0) slots[slot] = null;
        return t;
    }

    /** Перемещение стека: объединяет одинаковые типы, иначе меняет местами. */
    void move(int from, int to) {
        if (from == to) return;
        ItemStack a = slots[from], b = slots[to];
        if (a == null) return;
        if (b != null && b.type == a.type) {
            int put = Math.min(a.count, a.type.maxStack - b.count);
            b.count += put;
            a.count -= put;
            if (a.count <= 0) slots[from] = null;
        } else {
            slots[from] = b;
            slots[to] = a;
        }
    }

    int total(ItemType type) {
        int n = 0;
        for (ItemStack s : slots) if (s != null && s.type == type) n += s.count;
        return n;
    }
}
