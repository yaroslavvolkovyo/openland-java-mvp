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
    private final float supersample = readSupersample();

    private final Game game = new Game();
    private final SceneRenderer scene = new SceneRenderer();
    private final Hud hud = new Hud();

    private Renderer renderer;
    private BufferedImage frame;
    private BufferedImage overlay;
    private int overlayW, overlayH;
    private final BufferedImage grain = createGrain();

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

    /**
     * Множитель внутреннего разрешения 3D-сцены. 0.85 по умолчанию — запас под стабильные 60 fps;
     * 1.0 и 1.25 включают более резкую картинку, если машина справляется.
     */
    private static float readSupersample() {
        try {
            float value = Float.parseFloat(System.getProperty("openland.ssaa", "0.85"));
            return Math.max(0.5f, Math.min(2f, value));
        } catch (NumberFormatException e) {
            return 0.85f;
        }
    }

    private static BufferedImage createGrain() {
        BufferedImage img = new BufferedImage(192, 192, BufferedImage.TYPE_INT_ARGB);
        java.util.Random random = new java.util.Random(1337);
        for (int y = 0; y < 192; y++) {
            for (int x = 0; x < 192; x++) {
                int v = random.nextInt(4);
                int alpha = v == 0 ? 26 : v == 1 ? 16 : v == 2 ? 10 : 0;
                int g = v == 3 ? 0 : 255;
                img.setRGB(x, y, (alpha << 24) | (g << 16) | (g << 8) | g);
            }
        }
        return img;
    }

    /** Плёночное зерно, тёплый фильтр и тяжёлая виньетка в духе Death Rally. */
    private void drawCinematicOverlay(Graphics2D g, int pw, int ph) {
        if (overlay == null || overlayW != pw || overlayH != ph) {
            overlayW = pw;
            overlayH = ph;
            overlay = new BufferedImage(pw, ph, BufferedImage.TYPE_INT_ARGB);
            Graphics2D vg = overlay.createGraphics();
            vg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            vg.setPaint(new RadialGradientPaint(new java.awt.geom.Point2D.Float(pw / 2f, ph / 2f),
                    (float) Math.hypot(pw, ph) * 0.58f, new float[]{0.42f, 1f},
                    new Color[]{new Color(0, 0, 0, 0), new Color(0, 0, 0, 185)}));
            vg.fillRect(0, 0, pw, ph);
            vg.setColor(new Color(255, 96, 24, 14));
            vg.fillRect(0, 0, pw, ph);
            vg.setColor(new Color(8, 5, 4, 18));
            vg.fillRect(0, 0, pw, ph);
            vg.setPaint(new TexturePaint(grain,
                    new java.awt.geom.Rectangle2D.Float(0, 0, 192, 192)));
            vg.fillRect(0, 0, pw, ph);
            vg.dispose();
        }
        g.drawImage(overlay, 0, 0, null);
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
        double factor = renderScale > 1 ? 1.0 / renderScale : supersample;
        if (factor > 1.0) {
            // на больших окнах отключаем SSAA, чтобы не проседать по кадрам
            double maxFactor = Math.sqrt(1_700_000.0 / ((double) pw * ph));
            if (factor > maxFactor) factor = Math.max(1.0, maxFactor);
        }
        int rw = Math.max(160, (int) Math.round(pw * factor));
        int rh = Math.max(90, (int) Math.round(ph * factor));
        if (renderer == null || renderer.w != rw || renderer.h != rh) {
            frame = new BufferedImage(rw, rh, BufferedImage.TYPE_INT_RGB);
            int[] pixels = ((DataBufferInt) frame.getRaster().getDataBuffer()).getData();
            renderer = new Renderer(rw, rh, pixels, VFOV);
        }
        scene.render(game, renderer);

        Graphics2D g = (Graphics2D) g0;
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(frame, 0, 0, pw, ph, null);
        drawCinematicOverlay(g, pw, ph);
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
