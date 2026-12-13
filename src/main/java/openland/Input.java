package openland;

import java.util.ArrayDeque;

/** Состояние клавиатуры и мыши, заполняется из Swing, читается игрой. */
final class Input {
    private final boolean[] down = new boolean[1024];
    final ArrayDeque<Integer> pressed = new ArrayDeque<>();
    float mouseDx, mouseDy;
    int wheel;

    boolean isDown(int keyCode) {
        return keyCode >= 0 && keyCode < down.length && down[keyCode];
    }

    void keyDown(int code) {
        if (code < 0 || code >= down.length) return;
        if (!down[code]) pressed.add(code);
        down[code] = true;
    }

    void keyUp(int code) {
        if (code >= 0 && code < down.length) down[code] = false;
    }

    void releaseAll() {
        java.util.Arrays.fill(down, false);
    }
}
