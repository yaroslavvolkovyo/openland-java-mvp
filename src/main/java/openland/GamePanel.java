package openland;

import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;

/** Swing-панель: игровой цикл, ввод с клавиатуры и мыши, вывод кадра. */
@SuppressWarnings("serial")
final class GamePanel extends JPanel implements KeyListener, MouseListener, MouseMotionListener, MouseWheelListener {
    private static final float VFOV = 70f;
    private final int renderScale = Math.max(1, Integer.getInteger("openland.scale", 1));

    private final Game game = new Game();
    private final SceneRenderer scene = new SceneRenderer();
    private final Hud hud = new Hud();

    private Renderer renderer;
    private BufferedImage frame;

    private Robot robot;
    private final Cursor blankCursor;
    private boolean cursorHidden;
    private int mouseX, mouseY;

    private long lastTick = System.nanoTime();
    private long fpsStamp = System.nanoTime();
    private int fpsFrames, fps;

    GamePanel() {
        setPreferredSize(new Dimension(1280, 720));
        setFocusable(true);
        setFocusTraversalKeysEnabled(false);   // чтобы Tab доходил до игры
        setBackground(Color.BLACK);
        addKeyListener(this);
        addMouseListener(this);
        addMouseMotionListener(this);
        addMouseWheelListener(this);
        addFocusListener(new FocusAdapter() {
            @Override
            public void focusLost(FocusEvent e) {
                game.input.releaseAll();
                game.captured = false;
            }
        });
        try {
            robot = new Robot();
        } catch (AWTException | SecurityException e) {
            robot = null;   // без Robot мышь не захватывается — остаются стрелки
        }
        blankCursor = Toolkit.getDefaultToolkit().createCustomCursor(
                new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB), new Point(0, 0), "blank");
    }

    void start() {
        new Timer(8, e -> tick()).start();
    }

    private void tick() {
        long now = System.nanoTime();
        float dt = Math.min(0.05f, (now - lastTick) / 1e9f);
        lastTick = now;
        game.update(dt);

        boolean wantHidden = game.captured && !game.inventoryOpen && !game.storeOpen && !game.trunkOpen;
        if (wantHidden != cursorHidden) {
            setCursor(wantHidden ? blankCursor : Cursor.getDefaultCursor());
            cursorHidden = wantHidden;
        }
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g0) {
        super.paintComponent(g0);
        int pw = getWidth(), ph = getHeight();
        if (pw < 2 || ph < 2) return;
        int rw = Math.max(160, pw / renderScale), rh = Math.max(90, ph / renderScale);
        if (renderer == null || renderer.w != rw || renderer.h != rh) {
            frame = new BufferedImage(rw, rh, BufferedImage.TYPE_INT_RGB);
            int[] pixels = ((DataBufferInt) frame.getRaster().getDataBuffer()).getData();
            renderer = new Renderer(rw, rh, pixels, VFOV);
        }
        scene.render(game, renderer);

        Graphics2D g = (Graphics2D) g0;
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(frame, 0, 0, pw, ph, null);
        hud.draw(g, game, pw, ph, mouseX, mouseY, fps);

        fpsFrames++;
        long now = System.nanoTime();
        if (now - fpsStamp >= 1_000_000_000L) {
            fps = fpsFrames;
            fpsFrames = 0;
            fpsStamp = now;
        }
    }

    // ------------------------------------------------------------------ клавиатура

    @Override public void keyPressed(KeyEvent e) { game.input.keyDown(e.getKeyCode()); }
    @Override public void keyReleased(KeyEvent e) { game.input.keyUp(e.getKeyCode()); }
    @Override public void keyTyped(KeyEvent e) { }

    // ------------------------------------------------------------------ мышь

    private void centerMouse() {
        if (robot == null || !isShowing()) return;
        Point p = getLocationOnScreen();
        robot.mouseMove(p.x + getWidth() / 2, p.y + getHeight() / 2);
    }

    private void handleMove(MouseEvent e) {
        mouseX = e.getX();
        mouseY = e.getY();
        if (!game.captured || game.inventoryOpen || game.storeOpen || game.trunkOpen || robot == null) return;
        int dx = e.getX() - getWidth() / 2, dy = e.getY() - getHeight() / 2;
        if (dx != 0 || dy != 0) {
            game.input.mouseDx += dx;
            game.input.mouseDy += dy;
            centerMouse();
        }
    }

    @Override public void mouseMoved(MouseEvent e) { handleMove(e); }
    @Override public void mouseDragged(MouseEvent e) { handleMove(e); }

    @Override
    public void mousePressed(MouseEvent e) {
        requestFocusInWindow();
        if (!game.captured) {
            game.captured = true;
            centerMouse();
            return;
        }
        if (game.rouletteOpen) {
            if (!SwingUtilities.isLeftMouseButton(e)) return;
            int slot = hud.rouletteBetSlotAt(e.getX(), e.getY(), getWidth(), getHeight());
            if (slot >= 0) {
                game.placeRouletteBet(slot);
                return;
            }
            Game.RouletteColor color = hud.rouletteColorAt(e.getX(), e.getY(), getWidth(), getHeight());
            if (color != null) {
                game.chooseRouletteColor(color);
                return;
            }
            if (hud.rouletteSpinAt(e.getX(), e.getY(), getWidth(), getHeight())) {
                game.startRouletteSpin();
            } else if (hud.rouletteBackAt(e.getX(), e.getY(), getWidth(), getHeight())) {
                game.closeRoulette();
            }
        } else if (game.trunkOpen) {
            int encoded = hud.storageSlotAt(e.getX(), e.getY(), getWidth(), getHeight(), game);
            if (encoded < 0) return;
            game.dragFromTrunk = encoded >= 100;
            game.dragFrom = game.dragFromTrunk ? encoded - 100 : encoded;
            ItemStack stack = game.dragFromTrunk
                    ? game.car.trunk.slots[game.dragFrom] : game.inventory.slots[game.dragFrom];
            if (stack == null) game.dragFrom = -1;
            else if (!game.dragFromTrunk) game.selected = game.dragFrom;
        } else if (game.inventoryOpen) {
            int slot = hud.slotAt(e.getX(), e.getY(), getWidth(), getHeight());
            if (slot < 0) return;
            game.selected = slot;
            if (SwingUtilities.isRightMouseButton(e)) game.useSlot(slot);
            else if (game.inventory.slots[slot] != null) game.dragFrom = slot;
        } else if (!game.storeOpen && !game.player.inCar && SwingUtilities.isLeftMouseButton(e)) {
            game.fireSawedOff();
        }
    }

    @Override
    public void mouseReleased(MouseEvent e) {
        if (game.trunkOpen && game.dragFrom >= 0) {
            int encoded = hud.storageSlotAt(e.getX(), e.getY(), getWidth(), getHeight(), game);
            if (encoded >= 0) {
                boolean toTrunk = encoded >= 100;
                int to = toTrunk ? encoded - 100 : encoded;
                game.transferStorage(game.dragFromTrunk, game.dragFrom, toTrunk, to);
            }
        } else if (game.inventoryOpen && game.dragFrom >= 0) {
            int slot = hud.slotAt(e.getX(), e.getY(), getWidth(), getHeight());
            if (slot >= 0 && slot != game.dragFrom) {
                game.inventory.move(game.dragFrom, slot);
                game.selected = slot;
            }
        }
        game.dragFrom = -1;
        game.dragFromTrunk = false;
    }

    @Override public void mouseWheelMoved(MouseWheelEvent e) { game.input.wheel += e.getWheelRotation(); }
    @Override public void mouseClicked(MouseEvent e) { }
    @Override public void mouseEntered(MouseEvent e) { }
    @Override public void mouseExited(MouseEvent e) { }
}
