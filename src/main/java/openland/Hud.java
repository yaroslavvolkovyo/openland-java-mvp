package openland;

import java.awt.*;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;

/** 2D-интерфейс поверх 3D-картинки: прицел, полосы, хотбар, инвентарь, спидометр, подсказки. */
final class Hud {
    static final int COLS = 4, ROWS = 1;
    private static final int TRUNK_COLS = 5, TRUNK_ROWS = 4, TRUNK_SLOT_OFFSET = 100;

    // палитра в духе Death Rally: тёмный металл, ржавчина, предупреждающий оранжевый
    private static final Color HUD_PANEL = new Color(25, 18, 14, 225);
    private static final Color HUD_PANEL_LIGHT = new Color(39, 28, 22, 238);
    private static final Color HUD_EDGE = new Color(190, 104, 46, 160);
    private static final Color HUD_ACCENT = new Color(255, 172, 64);
    private static final Color HUD_TEXT = new Color(245, 234, 214);
    private static final Color HUD_DANGER = new Color(226, 74, 48);

    private final java.util.HashMap<Integer, java.awt.image.BufferedImage> iconCache = new java.util.HashMap<>();
    private final java.util.HashMap<Integer, Font> fontCache = new java.util.HashMap<>();

    private float ui = 1f;
    private int W, H;

    // ------------------------------------------------------------------ геометрия слотов

    private void layout(int w, int h) {
        W = w;
        H = h;
        ui = Math.max(0.7f, h / 720f);
    }

    Rectangle slotRect(int i, boolean inventoryOpen) {
        if (inventoryOpen) {
            float slot = 64 * ui, gap = 8 * ui, title = 46 * ui;
            float pw = COLS * slot + (COLS + 1) * gap;
            float ph = ROWS * slot + (ROWS + 1) * gap + title + 40 * ui;
            float px = (W - pw) / 2f, py = (H - ph) / 2f;
            int col = i % COLS, row = i / COLS;
            return new Rectangle(Math.round(px + gap + col * (slot + gap)),
                    Math.round(py + title + gap + row * (slot + gap)), Math.round(slot), Math.round(slot));
        }
        float slot = 54 * ui, gap = 6 * ui;
        float total = COLS * slot + (COLS - 1) * gap;
        float x0 = (W - total) / 2f, y0 = H - slot - 14 * ui;
        return new Rectangle(Math.round(x0 + i * (slot + gap)), Math.round(y0), Math.round(slot), Math.round(slot));
    }

    /** Индекс слота под курсором в открытом инвентаре или -1. */
    int slotAt(int mx, int my, int w, int h) {
        layout(w, h);
        for (int i = 0; i < COLS * ROWS; i++) {
            if (slotRect(i, true).contains(mx, my)) return i;
        }
        return -1;
    }

    int storageSlotAt(int mx, int my, int w, int h, Game game) {
        layout(w, h);
        for (int i = 0; i < game.inventory.slots.length; i++) {
            if (storageBagSlotRect(i).contains(mx, my)) return i;
        }
        for (int i = 0; i < game.car.trunk.slots.length; i++) {
            if (storageTrunkSlotRect(i).contains(mx, my)) return TRUNK_SLOT_OFFSET + i;
        }
        return -1;
    }

    int rouletteBetSlotAt(int mx, int my, int w, int h) {
        layout(w, h);
        for (int i = 0; i < COLS; i++) {
            if (rouletteSlotRect(i).contains(mx, my)) return i;
        }
        return -1;
    }

    Game.RouletteColor rouletteColorAt(int mx, int my, int w, int h) {
        layout(w, h);
        for (Game.RouletteColor color : Game.RouletteColor.values()) {
            if (rouletteColorRect(color).contains(mx, my)) return color;
        }
        return null;
    }

    boolean rouletteSpinAt(int mx, int my, int w, int h) {
        layout(w, h);
        return rouletteSpinRect().contains(mx, my);
    }

    boolean rouletteBackAt(int mx, int my, int w, int h) {
        layout(w, h);
        return rouletteBackRect().contains(mx, my);
    }

    private Rectangle rouletteSlotRect(int index) {
        float slot = 58 * ui, gap = 10 * ui;
        int x0 = W / 2 - Math.round(420 * ui), y0 = H / 2 - Math.round(108 * ui);
        return new Rectangle(x0 + Math.round((index % 2) * (slot + gap)),
                y0 + Math.round((index / 2) * (slot + gap)), Math.round(slot), Math.round(slot));
    }

    private Rectangle rouletteColorRect(Game.RouletteColor color) {
        int index = color.ordinal();
        return new Rectangle(W / 2 + Math.round(175 * ui),
                H / 2 - Math.round(112 * ui) + Math.round(index * 50 * ui),
                Math.round(200 * ui), Math.round(40 * ui));
    }

    private Rectangle rouletteSpinRect() {
        return new Rectangle(W / 2 + Math.round(175 * ui), H / 2 + Math.round(52 * ui),
                Math.round(200 * ui), Math.round(48 * ui));
    }

    private Rectangle rouletteBackRect() {
        return new Rectangle(W / 2 + Math.round(175 * ui), H / 2 + Math.round(112 * ui),
                Math.round(200 * ui), Math.round(38 * ui));
    }

    // ------------------------------------------------------------------ главный метод

    void draw(Graphics2D g, Game game, int w, int h, int mouseX, int mouseY, int fps) {
        layout(w, h);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        if (!game.player.inCar && !game.inventoryOpen && !game.storeOpen && !game.trunkOpen) drawDetectorTool(g, game);
        if (game.player.inCar) drawDashboard(g, game);
        if (!game.inventoryOpen && !game.storeOpen && !game.trunkOpen) drawCrosshair(g, game);
        if (!game.player.inCar && !game.inventoryOpen && !game.storeOpen && !game.trunkOpen) {
            drawShotgun(g);
        }
        drawStatusBars(g, game);
        if (game.player.inCar) drawSpeedometer(g, game);
        if (!game.inventoryOpen && !game.storeOpen && !game.trunkOpen) drawHotbar(g, game);
        drawWallet(g, game);
        if (game.detectorTimer > 0f && !game.player.inCar) drawDetector(g, game);
        drawCompass(g, game);
        drawMessage(g, game);
        drawDebug(g, game, fps);
        if (game.inventoryOpen) drawInventory(g, game, mouseX, mouseY);
        if (game.trunkOpen) drawTrunk(g, game, mouseX, mouseY);
        if (game.rouletteOpen) drawRoulette(g, game);
        else if (game.storeOpen) drawStore(g, game);
        if (!game.captured) drawPause(g);
    }

    // ------------------------------------------------------------------ элементы

    private void drawCrosshair(Graphics2D g, Game game) {
        int cx = W / 2, cy = H / 2, s = Math.round(7 * ui);
        g.setStroke(new BasicStroke(2f * ui));
        g.setColor(new Color(0, 0, 0, 120));
        g.drawLine(cx - s - 1, cy + 1, cx + s + 1, cy + 1);
        g.drawLine(cx + 1, cy - s - 1, cx + 1, cy + s + 1);
        Color crosshair = game.headshotMarkerTimer > 0f ? new Color(255, 218, 90)
                : game.hitMarkerTimer > 0f ? new Color(255, 130, 70)
                : game.targetItem != null ? new Color(255, 190, 80) : new Color(255, 202, 112, 235);
        g.setColor(crosshair);
        g.drawLine(cx - s, cy, cx + s, cy);
        g.drawLine(cx, cy - s, cx, cy + s);
        g.fillOval(cx - 1, cy - 1, 3, 3);
        if (game.headshotMarkerTimer > 0f) {
            g.setFont(font(14, true));
            drawCentered(g, "ПОПАДАНИЕ В ГОЛОВУ", cx, cy + Math.round(68 * ui),
                    new Color(255, 220, 105));
        }
        if (game.prompt != null) {
            g.setFont(font(18, true));
            drawCentered(g, game.prompt, cx, cy + Math.round(48 * ui), Color.WHITE);
        }
    }

    private void drawShotgun(Graphics2D g) {
        g.setFont(font(14, true));
        drawShadow(g, "ОБРЕЗ · ∞ патронов", W - Math.round(190 * ui),
                H - Math.round(32 * ui), new Color(255, 238, 193));
    }

    private void drawStatusBars(Graphics2D g, Game game) {
        int x = Math.round(20 * ui), bw = Math.round(200 * ui), bh = Math.round(16 * ui);
        int y = H - Math.round(70 * ui);
        bar(g, x, y, bw, bh, game.player.health / 100f, new Color(204, 56, 42), "Здоровье");
        bar(g, x, y + Math.round(26 * ui), bw, bh, game.player.hunger / 100f, new Color(214, 138, 42), "Сытость");
    }

    private void bar(Graphics2D g, int x, int y, int w, int h, float frac, Color c, String label) {
        frac = Math.max(0f, Math.min(1f, frac));
        g.setColor(new Color(0, 0, 0, 150));
        g.fillRoundRect(x - 2, y - 2, w + 4, h + 4, 8, 8);
        g.setColor(c);
        g.fillRoundRect(x, y, Math.round(w * frac), h, 6, 6);
        g.setFont(font(12, true));
        drawShadow(g, label + "  " + Math.round(frac * 100), x + 6, y + h - Math.round(3 * ui), Color.WHITE);
    }

    private void drawHotbar(Graphics2D g, Game game) {
        for (int i = 0; i < COLS; i++) {
            drawSlot(g, game, i, slotRect(i, false), i == game.selected, false);
            Rectangle r = slotRect(i, false);
            g.setFont(font(11, true));
            drawShadow(g, String.valueOf(i + 1), r.x + 4, r.y + Math.round(13 * ui), new Color(255, 255, 255, 190));
        }
    }

    private void drawSlot(Graphics2D g, Game game, int index, Rectangle r, boolean selected, boolean hoverFade) {
        drawSlot(g, game, game.inventory, index, r, selected);
    }

    private void drawSlot(Graphics2D g, Game game, Inventory inventory, int index, Rectangle r, boolean selected) {
        g.setColor(HUD_PANEL_LIGHT);
        g.fillRoundRect(r.x, r.y, r.width, r.height, 10, 10);
        ItemStack s = inventory.slots[index];
        boolean draggingThisSlot = game.dragFrom == index && (inventory == game.inventory
                ? game.inventoryOpen || game.trunkOpen && !game.dragFromTrunk
                : game.trunkOpen && game.dragFromTrunk);
        if (s != null && !draggingThisSlot) drawItemIcon(g, s, r);
        g.setStroke(new BasicStroke(selected ? 3f : 1.5f));
        g.setColor(selected ? HUD_ACCENT : new Color(214, 148, 92, 85));
        g.drawRoundRect(r.x, r.y, r.width, r.height, 10, 10);
    }

    private void drawItemIcon(Graphics2D g, ItemStack s, Rectangle r) {
        int pad = Math.round(r.width * 0.13f);
        int size = Math.max(8, Math.round(r.width - pad * 2f));
        int key = s.type.ordinal() * 10000 + size;
        java.awt.image.BufferedImage icon = iconCache.get(key);
        if (icon == null) {
            icon = new java.awt.image.BufferedImage(size, size, java.awt.image.BufferedImage.TYPE_INT_ARGB);
            Graphics2D ig = icon.createGraphics();
            ig.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            ig.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            ig.scale(size / 100f, size / 100f);
            drawIconArt(ig, s.type);
            ig.dispose();
            iconCache.put(key, icon);
        }
        g.drawImage(icon, r.x + pad, r.y + pad, null);
        if (s.count > 1) {
            g.setFont(font(13, true));
            String n = String.valueOf(s.count);
            FontMetrics f2 = g.getFontMetrics();
            drawShadow(g, n, r.x + r.width - f2.stringWidth(n) - 4, r.y + r.height - 4, Color.WHITE);
        }
    }

    /** Векторные иконки предметов вместо цветных квадратов с буквой. */
    private void drawIconArt(Graphics2D g, ItemType type) {
        // мягкая тень под предметом
        g.setColor(new Color(0, 0, 0, 70));
        g.fillOval(14, 74, 72, 18);
        switch (type) {
            case APPLE -> {
                g.setPaint(new GradientPaint(30, 24, new Color(255, 110, 90), 72, 84, new Color(150, 22, 26)));
                g.fillOval(22, 26, 56, 60);
                g.setColor(new Color(255, 255, 255, 70));
                g.fillOval(32, 35, 15, 20);
                g.setColor(new Color(85, 54, 28));
                g.setStroke(new BasicStroke(6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.drawLine(50, 28, 52, 12);
                Graphics2D leaf = (Graphics2D) g.create();
                leaf.rotate(-0.45, 56, 18);
                leaf.setPaint(new GradientPaint(48, 10, new Color(112, 205, 82), 76, 22, new Color(42, 130, 52)));
                leaf.fillOval(52, 8, 24, 14);
                leaf.dispose();
            }
            case WOOD -> {
                drawLog(g, 18, 28, 64, 24, new Color(196, 143, 81), new Color(112, 71, 37));
                drawLog(g, 12, 52, 72, 27, new Color(160, 108, 57), new Color(82, 50, 24));
            }
            case STONE -> {
                int[] xs = {20, 34, 62, 84, 88, 70, 42, 18};
                int[] ys = {54, 30, 25, 42, 62, 82, 86, 72};
                Path2D.Float rock = new Path2D.Float();
                rock.moveTo(xs[0], ys[0]);
                for (int i = 1; i < xs.length; i++) rock.lineTo(xs[i], ys[i]);
                rock.closePath();
                g.setPaint(new GradientPaint(28, 20, new Color(176, 182, 190), 76, 88, new Color(88, 94, 102)));
                g.fill(rock);
                g.setColor(new Color(255, 255, 255, 55));
                g.fillOval(34, 36, 18, 12);
                g.setColor(new Color(40, 44, 50, 80));
                g.setStroke(new BasicStroke(3f));
                g.drawLine(48, 58, 64, 74);
                g.drawLine(64, 74, 80, 68);
            }
            case SCRAP -> {
                Graphics2D piece = (Graphics2D) g.create();
                piece.rotate(0.18, 50, 52);
                piece.setPaint(new GradientPaint(18, 32, new Color(214, 222, 232), 80, 74, new Color(112, 122, 134)));
                piece.fillRoundRect(16, 36, 68, 26, 6, 6);
                piece.setColor(new Color(70, 78, 88));
                piece.setStroke(new BasicStroke(3f));
                piece.drawRoundRect(16, 36, 68, 26, 6, 6);
                piece.setColor(new Color(238, 242, 247));
                piece.fillOval(24, 44, 8, 8);
                piece.fillOval(68, 44, 8, 8);
                piece.dispose();
                g.setPaint(new GradientPaint(24, 66, new Color(180, 190, 202), 76, 84, new Color(92, 102, 114)));
                g.fillRoundRect(30, 68, 40, 16, 5, 5);
            }
            case MEDKIT -> {
                g.setColor(new Color(45, 48, 54));
                g.setStroke(new BasicStroke(7f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.drawArc(38, 16, 24, 26, 180, 180);
                g.setPaint(new GradientPaint(22, 28, new Color(255, 255, 252), 78, 86, new Color(198, 202, 198)));
                g.fillRoundRect(18, 32, 64, 52, 12, 12);
                g.setColor(new Color(186, 190, 188));
                g.setStroke(new BasicStroke(3f));
                g.drawRoundRect(18, 32, 64, 52, 12, 12);
                g.setColor(new Color(218, 54, 48));
                g.fillRoundRect(45, 40, 10, 36, 3, 3);
                g.fillRoundRect(32, 53, 36, 10, 3, 3);
            }
            case FUEL -> {
                g.setPaint(new GradientPaint(26, 26, new Color(255, 142, 40), 74, 86, new Color(186, 78, 12)));
                g.fillRoundRect(22, 32, 56, 54, 9, 9);
                g.setColor(new Color(70, 60, 50));
                g.fillRoundRect(38, 17, 18, 14, 4, 4);
                g.setStroke(new BasicStroke(6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.drawArc(52, 22, 22, 18, 200, 140);
                g.setColor(new Color(100, 42, 10));
                g.setStroke(new BasicStroke(4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.drawLine(34, 42, 66, 76);
                g.drawLine(66, 42, 34, 76);
                g.setColor(new Color(255, 229, 173));
                g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 16));
                g.drawString("F", 47, 62);
            }
            case METAL_DETECTOR -> {
                g.setStroke(new BasicStroke(5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.setColor(new Color(58, 67, 68));
                g.drawLine(66, 34, 60, 66);
                g.setPaint(new GradientPaint(24, 32, new Color(242, 205, 88), 72, 82, new Color(160, 117, 34)));
                g.fillOval(34, 10, 46, 28);
                g.setColor(new Color(40, 46, 48));
                g.fillRoundRect(52, 18, 22, 26, 5, 5);
                g.setColor(new Color(120, 220, 190));
                g.fillOval(60, 24, 7, 7);
                g.setColor(new Color(168, 185, 181));
                g.setStroke(new BasicStroke(5f));
                g.drawOval(14, 66, 42, 18);
                g.setColor(new Color(58, 67, 68));
                g.setStroke(new BasicStroke(5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.drawLine(58, 66, 78, 88);
            }
            case OLD_COIN -> {
                g.setPaint(new GradientPaint(28, 22, new Color(255, 236, 154), 72, 82, new Color(181, 121, 18)));
                g.fillOval(22, 22, 58, 58);
                g.setColor(new Color(112, 72, 10));
                g.setStroke(new BasicStroke(4f));
                g.drawOval(29, 29, 44, 44);
                g.setPaint(new Color(255, 244, 190, 180));
                g.fillOval(36, 34, 12, 12);
                g.setColor(new Color(122, 80, 12));
                g.fill(starShape(51, 51, 15, 7, 5));
            }
            case SILVER_RING -> {
                g.setPaint(new GradientPaint(20, 20, new Color(248, 252, 255), 78, 84, new Color(124, 143, 158)));
                g.setStroke(new BasicStroke(11f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.drawOval(26, 34, 46, 46);
                g.setPaint(new GradientPaint(40, 14, new Color(160, 235, 255), 62, 36, new Color(52, 130, 195)));
                int[] xs = {50, 60, 50, 40}, ys = {10, 24, 36, 24};
                Path2D.Float gem = new Path2D.Float();
                gem.moveTo(xs[0], ys[0]);
                for (int i = 1; i < xs.length; i++) gem.lineTo(xs[i], ys[i]);
                gem.closePath();
                g.fill(gem);
                g.setColor(new Color(232, 250, 255, 170));
                g.fillOval(46, 18, 6, 6);
            }
            case ANCIENT_RELIC -> {
                int[] xs = {50, 72, 66, 58, 42, 34, 28};
                int[] ys = {10, 32, 56, 84, 84, 56, 32};
                Path2D.Float crystal = new Path2D.Float();
                crystal.moveTo(xs[0], ys[0]);
                for (int i = 1; i < xs.length; i++) crystal.lineTo(xs[i], ys[i]);
                crystal.closePath();
                g.setPaint(new GradientPaint(32, 14, new Color(214, 175, 255), 74, 84, new Color(88, 44, 150)));
                g.fill(crystal);
                g.setColor(new Color(255, 255, 255, 60));
                g.fillPolygon(new int[]{50, 44, 52}, new int[]{16, 42, 62}, 3);
                g.setColor(new Color(229, 179, 62));
                g.fillRoundRect(32, 50, 40, 8, 4, 4);
                g.setColor(new Color(95, 168, 240));
                g.fillOval(46, 50, 9, 9);
            }
            case SNEAKERS -> {
                g.setPaint(new GradientPaint(16, 42, new Color(255, 255, 252), 80, 82, new Color(200, 205, 206)));
                Path2D.Float shoe = new Path2D.Float();
                shoe.moveTo(14, 70);
                shoe.lineTo(18, 46);
                shoe.quadTo(30, 42, 36, 52);
                shoe.lineTo(52, 62);
                shoe.quadTo(72, 62, 86, 72);
                shoe.lineTo(86, 82);
                shoe.lineTo(14, 82);
                shoe.closePath();
                g.fill(shoe);
                g.setColor(new Color(48, 54, 60));
                g.fillRoundRect(14, 78, 72, 9, 4, 4);
                g.setColor(new Color(58, 166, 211));
                g.setStroke(new BasicStroke(6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.drawLine(34, 56, 48, 68);
                g.setColor(new Color(112, 118, 124));
                g.setStroke(new BasicStroke(3f));
                g.drawLine(36, 48, 46, 56);
                g.drawLine(42, 44, 52, 52);
                g.drawLine(48, 40, 58, 48);
            }
            case GOLD_INGOT -> {
                g.setPaint(new GradientPaint(20, 30, new Color(255, 232, 128), 78, 84, new Color(181, 114, 10)));
                Path2D.Float ingot = new Path2D.Float();
                ingot.moveTo(22, 46);
                ingot.lineTo(78, 46);
                ingot.lineTo(88, 78);
                ingot.lineTo(12, 78);
                ingot.closePath();
                g.fill(ingot);
                g.setPaint(new GradientPaint(30, 26, new Color(255, 247, 185), 70, 48, new Color(220, 163, 36)));
                g.fillPolygon(new int[]{32, 68, 78, 22}, new int[]{30, 30, 46, 46}, 4);
                g.setColor(new Color(255, 255, 225, 160));
                g.fillRoundRect(36, 34, 28, 5, 3, 3);
                g.setColor(new Color(128, 78, 8));
                g.setStroke(new BasicStroke(3f));
                g.drawLine(26, 68, 74, 68);
            }
            default -> {
                Color c = new Color(type.color);
                g.setColor(c);
                g.fillRoundRect(16, 16, 68, 68, 14, 14);
                g.setColor(c.darker().darker());
                g.setStroke(new BasicStroke(3f));
                g.drawRoundRect(16, 16, 68, 68, 14, 14);
                g.setFont(font(40, true));
                String letter = type.title.substring(0, 1);
                FontMetrics fm = g.getFontMetrics();
                g.setColor(isLight(c) ? new Color(30, 30, 30) : Color.WHITE);
                g.drawString(letter, (100 - fm.stringWidth(letter)) / 2f, 50f + (fm.getAscent() - fm.getDescent()) / 2f);
            }
        }
    }

    private void drawLog(Graphics2D g, int x, int y, int w, int h, Color light, Color dark) {
        g.setPaint(new GradientPaint(x, y, light, x + w, y + h, dark));
        g.fillRoundRect(x, y, w, h, h, h);
        g.setColor(dark.darker());
        g.setStroke(new BasicStroke(2.5f));
        g.drawRoundRect(x, y, w, h, h, h);
        g.setColor(new Color(226, 190, 139));
        g.fillOval(x + w - h + 3, y + 3, h - 6, h - 6);
        g.setColor(new Color(138, 93, 47));
        g.setStroke(new BasicStroke(2f));
        g.drawOval(x + w - h + 9, y + 8, h - 15, h - 15);
        g.setColor(new Color(255, 255, 255, 40));
        g.drawLine(x + 6, Math.round(y + h * 0.35f), Math.round(x + w - h * 0.6f), Math.round(y + h * 0.35f));
    }

    private Path2D starShape(float cx, float cy, float outer, float inner, int points) {
        Path2D.Float path = new Path2D.Float();
        for (int i = 0; i < points * 2; i++) {
            double a = -Math.PI / 2 + i * Math.PI / points;
            float r = i % 2 == 0 ? outer : inner;
            float x = cx + (float) Math.cos(a) * r;
            float y = cy + (float) Math.sin(a) * r;
            if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
        }
        path.closePath();
        return path;
    }

    private static boolean isLight(Color c) {
        return (c.getRed() * 299 + c.getGreen() * 587 + c.getBlue() * 114) / 1000 > 150;
    }

    private void drawCompass(Graphics2D g, Game game) {
        float yaw = game.camYaw;
        int deg = Math.floorMod(Math.round((float) Math.toDegrees(yaw)), 360);
        String[] names = {"С", "СВ", "В", "ЮВ", "Ю", "ЮЗ", "З", "СЗ"};
        String dir = names[Math.floorMod(Math.round(deg / 45f), 8)];
        g.setFont(font(15, true));
        drawCentered(g, dir + "  " + deg + "°", W / 2, Math.round(26 * ui), new Color(255, 255, 255, 220));
        if (!game.leprechauns.isEmpty()) {
            Leprechaun nearest = null;
            float distance = Float.MAX_VALUE;
            for (Leprechaun leprechaun : game.leprechauns) {
                float d = (float) Math.hypot(leprechaun.x - game.player.x, leprechaun.z - game.player.z);
                if (d < distance) {
                    nearest = leprechaun;
                    distance = d;
                }
            }
            if (nearest != null) {
                float targetYaw = (float) Math.atan2(nearest.x - game.player.x, nearest.z - game.player.z);
                float relativeYaw = (float) Math.atan2(Math.sin(targetYaw - game.camYaw),
                        Math.cos(targetYaw - game.camYaw));
                String direction = Math.abs(relativeYaw) > 2.35f ? "сзади"
                        : relativeYaw > 0.35f ? "справа"
                        : relativeYaw < -0.35f ? "слева" : "впереди";
                g.setFont(font(14, true));
                drawShadow(g, "Лепрекон · " + Math.round(distance) + " м · " + direction,
                        Math.round(20 * ui), Math.round(54 * ui), new Color(255, 220, 100));
            }
        }
    }

    private void drawMessage(Graphics2D g, Game game) {
        if (game.messageTimer <= 0f || game.message.isEmpty()) return;
        float a = Math.min(1f, game.messageTimer * 2f);
        g.setFont(font(20, true));
        drawCentered(g, game.message, W / 2, Math.round(70 * ui), new Color(255, 255, 255, Math.round(255 * a)));
    }

    private void drawDebug(Graphics2D g, Game game, int fps) {
        g.setFont(font(12, false));
        String s = String.format("FPS %d   x %.0f  y %.1f  z %.0f", fps, game.player.x, game.player.y, game.player.z);
        drawShadow(g, s, Math.round(12 * ui), Math.round(18 * ui), new Color(255, 255, 255, 180));
    }

    private void drawWallet(Graphics2D g, Game game) {
        int x = W - Math.round(155 * ui), y = Math.round(48 * ui);
        g.setColor(HUD_PANEL);
        g.fillRoundRect(x, y, Math.round(135 * ui), Math.round(34 * ui), 8, 8);
        g.setColor(HUD_EDGE);
        g.setStroke(new BasicStroke(1.5f));
        g.drawRoundRect(x, y, Math.round(135 * ui), Math.round(34 * ui), 8, 8);
        hazardStrip(g, x + Math.round(6 * ui), y + Math.round(3 * ui),
                Math.round(123 * ui), Math.round(5 * ui));
        g.setFont(font(18, true));
        drawCentered(g, "$" + game.cash, x + Math.round(67 * ui), y + Math.round(26 * ui), HUD_ACCENT);
    }

    private void drawDetector(Graphics2D g, Game game) {
        int cx = W / 2, y = Math.round(112 * ui);
        String label;
        if (game.detectorTarget == null) label = "МЕТАЛЛОИСКАТЕЛЬ · СИГНАЛ НЕ НАЙДЕН";
        else if (game.detectorStrength > 0.72f) label = "СИЛЬНЫЙ СИГНАЛ · " + game.detectorDistance + " м";
        else if (game.detectorStrength > 0.35f) label = "СИГНАЛ · " + game.detectorDistance + " м";
        else label = "СЛАБЫЙ СИГНАЛ · " + game.detectorDistance + " м";
        g.setFont(font(15, true));
        drawCentered(g, label, cx, y, Color.WHITE);
        int width = Math.round(240 * ui), height = Math.round(12 * ui);
        int x = cx - width / 2, by = y + Math.round(9 * ui);
        g.setColor(new Color(0, 0, 0, 170));
        g.fillRoundRect(x, by, width, height, 8, 8);
        g.setColor(game.detectorStrength > 0.65f ? new Color(255, 205, 75) : new Color(120, 205, 170));
        g.fillRoundRect(x, by, Math.round(width * game.detectorStrength), height, 8, 8);
    }

    private void drawDetectorTool(Graphics2D g, Game game) {
        int cx = W - Math.round(78 * ui), cy = H - Math.round(80 * ui);
        boolean active = game.detectorTimer > 0f;
        g.setStroke(new BasicStroke(7f * ui, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(42, 48, 48, 235));
        g.drawLine(cx + Math.round(18 * ui), cy - Math.round(7 * ui),
                cx + Math.round(38 * ui), cy - Math.round(67 * ui));
        g.setStroke(new BasicStroke(4f * ui, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(active ? new Color(255, 207, 89) : new Color(160, 190, 185));
        g.drawOval(cx - Math.round(28 * ui), cy - Math.round(10 * ui),
                Math.round(56 * ui), Math.round(20 * ui));
        g.setColor(new Color(30, 38, 40, 245));
        g.fillRoundRect(cx + Math.round(23 * ui), cy - Math.round(88 * ui),
                Math.round(31 * ui), Math.round(23 * ui), 6, 6);
        Color led = !active ? new Color(110, 190, 180)
                : game.detectorStrength > 0.72f ? new Color(255, 95, 55)
                : game.detectorStrength > 0.35f ? new Color(255, 190, 65)
                : new Color(150, 210, 170);
        g.setColor(led);
        g.fillOval(cx + Math.round(34 * ui), cy - Math.round(81 * ui),
                Math.round(8 * ui), Math.round(8 * ui));
    }

    private void drawStore(Graphics2D g, Game game) {
        g.setColor(new Color(8, 4, 3, 185));
        g.fillRect(0, 0, W, H);
        int cx = W / 2, top = H / 2 - Math.round(170 * ui);
        int px = cx - Math.round(395 * ui), py = top - Math.round(52 * ui);
        int pw = Math.round(790 * ui), ph = Math.round(306 * ui);
        g.setColor(HUD_PANEL_LIGHT);
        g.fillRoundRect(px, py, pw, ph, 16, 16);
        g.setColor(HUD_EDGE);
        g.setStroke(new BasicStroke(2f * ui));
        g.drawRoundRect(px, py, pw, ph, 16, 16);
        hazardStrip(g, px + Math.round(22 * ui), py + Math.round(10 * ui),
                pw - Math.round(44 * ui), Math.round(6 * ui));
        g.setFont(fontItalic(32, true));
        drawCentered(g, "МАГАЗИН НАХОДОК И ГАРАЖ", cx, top + Math.round(4 * ui), HUD_ACCENT);
        g.setFont(font(20, true));
        drawCentered(g, "Баланс: $" + game.cash, cx, top + Math.round(42 * ui), new Color(186, 232, 144));

        int sellCount = 0, sellTotal = 0;
        for (ItemStack stack : game.inventory.slots) {
            if (stack != null && stack.type.sellValue > 0) {
                sellCount += stack.count;
                sellTotal += stack.count * stack.type.sellValue;
            }
        }
        VehicleModel next = game.car.model.next();
        g.setFont(font(17, false));
        drawCentered(g, "Ваша машина: " + game.car.model.title, cx, top + Math.round(86 * ui), HUD_TEXT);
        drawCentered(g, "[1] Продать находки (" + sellCount + " шт.)  +$" + sellTotal,
                cx, top + Math.round(124 * ui), new Color(255, 214, 136));
        if (next == null) {
            drawCentered(g, "[2] Уже куплена лучшая машина", cx, top + Math.round(160 * ui), Color.LIGHT_GRAY);
        } else {
            int forestSpeed = Math.round(next.maxForward * next.forestSpeedFactor * 3.6f);
            drawCentered(g, "[2] Купить " + next.title + "  —  $" + next.price
                            + "  ·  лес до " + forestSpeed + " км/ч",
                    cx, top + Math.round(160 * ui), HUD_TEXT);
        }
        drawCentered(g, "[3] Рулетка у магазина",
                cx, top + Math.round(198 * ui), new Color(236, 156, 86));
        g.setFont(font(14, false));
        drawCentered(g, "Находки продаются только здесь · E или Esc — закрыть",
                cx, top + Math.round(232 * ui), new Color(224, 206, 184));
    }

    private void drawRoulette(Graphics2D g, Game game) {
        g.setColor(new Color(9, 5, 3, 195));
        g.fillRect(0, 0, W, H);
        int panelX = W / 2 - Math.round(470 * ui), panelY = H / 2 - Math.round(230 * ui);
        int panelW = Math.round(940 * ui), panelH = Math.round(460 * ui);
        g.setColor(HUD_PANEL_LIGHT);
        g.fillRoundRect(panelX, panelY, panelW, panelH, 20, 20);
        g.setColor(HUD_EDGE);
        g.setStroke(new BasicStroke(2f * ui));
        g.drawRoundRect(panelX, panelY, panelW, panelH, 20, 20);
        hazardStrip(g, panelX + Math.round(26 * ui), panelY + Math.round(14 * ui),
                panelW - Math.round(52 * ui), Math.round(6 * ui));

        g.setFont(fontItalic(28, true));
        drawCentered(g, "РУЛЕТКА У МАГАЗИНА", W / 2, panelY + Math.round(48 * ui), HUD_ACCENT);
        g.setFont(font(15, false));
        drawCentered(g, "Баланс: $" + game.cash, W / 2, panelY + Math.round(74 * ui),
                new Color(186, 232, 144));

        g.setFont(font(15, true));
        drawShadow(g, "ПРЕДМЕТ ДЛЯ СТАВКИ", panelX + Math.round(30 * ui),
                panelY + Math.round(105 * ui), new Color(242, 222, 177));
        for (int i = 0; i < game.inventory.slots.length; i++) {
            Rectangle rect = rouletteSlotRect(i);
            drawSlot(g, game, i, rect, i == game.rouletteBetSlot, false);
            ItemStack stack = game.inventory.slots[i];
            if (stack != null && stack.type.sellValue <= 0) {
                g.setColor(new Color(0, 0, 0, 150));
                g.fillRoundRect(rect.x, rect.y, rect.width, rect.height, 10, 10);
            }
        }
        g.setFont(font(12, false));
        drawShadow(g, "Кликните по предмету", panelX + Math.round(30 * ui),
                panelY + Math.round(262 * ui), new Color(220, 220, 225));
        drawShadow(g, "Ставка — 1 штука", panelX + Math.round(30 * ui),
                panelY + Math.round(281 * ui), new Color(220, 220, 225));

        ItemType betType = game.rouletteSpinning || game.rouletteBetType != null
                ? game.rouletteBetType
                : game.rouletteBetSlot >= 0 && game.inventory.slots[game.rouletteBetSlot] != null
                ? game.inventory.slots[game.rouletteBetSlot].type : null;
        if (betType != null) {
            Rectangle stake = new Rectangle(panelX + Math.round(77 * ui), panelY + Math.round(310 * ui),
                    Math.round(62 * ui), Math.round(62 * ui));
            drawItemIcon(g, new ItemStack(betType, 1), stake);
            g.setFont(font(13, true));
            drawShadow(g, betType.title, panelX + Math.round(30 * ui),
                    panelY + Math.round(392 * ui), Color.WHITE);
            drawShadow(g, "Цена ставки: $" + betType.sellValue, panelX + Math.round(30 * ui),
                    panelY + Math.round(412 * ui), new Color(240, 218, 155));
        }

        int wheelX = W / 2, wheelY = H / 2 + Math.round(4 * ui), radius = Math.round(132 * ui);
        drawRouletteWheel(g, game, wheelX, wheelY, radius);
        String resultText;
        Color resultColor;
        if (game.rouletteSpinning) {
            resultText = "Шарик крутится...";
            resultColor = Color.WHITE;
        } else if (game.rouletteResultNumber >= 0) {
            resultText = "Выпало " + game.rouletteResultNumber + " · "
                    + rouletteColorName(game.rouletteResultColor);
            resultColor = rouletteColorAwt(game.rouletteResultColor);
        } else {
            resultText = "Выберите цвет и нажмите «КРУТИТЬ»";
            resultColor = new Color(235, 235, 230);
        }
        g.setFont(font(14, true));
        drawCentered(g, resultText, wheelX, panelY + Math.round(410 * ui), resultColor);
        if (!game.rouletteSpinning && game.rouletteResultNumber >= 0) {
            String outcome = game.rouletteLastWon
                    ? "ВЫИГРЫШ +$" + game.rouletteLastPayout
                    : "СТАВКА ПРОИГРАЛА";
            g.setFont(font(13, true));
            drawCentered(g, outcome, wheelX, panelY + Math.round(432 * ui),
                    game.rouletteLastWon ? new Color(180, 238, 155) : new Color(245, 155, 145));
        }

        for (Game.RouletteColor color : Game.RouletteColor.values()) {
            Rectangle rect = rouletteColorRect(color);
            g.setColor(rouletteColorAwt(color));
            g.fillRoundRect(rect.x, rect.y, rect.width, rect.height, 12, 12);
            g.setStroke(new BasicStroke(color == game.rouletteSelectedColor ? 3f * ui : 1f * ui));
            g.setColor(color == game.rouletteSelectedColor
                    ? new Color(255, 220, 125) : new Color(255, 255, 255, 95));
            g.drawRoundRect(rect.x, rect.y, rect.width, rect.height, 12, 12);
            g.setFont(font(16, true));
            drawCentered(g, rouletteColorName(color), rect.x + rect.width / 2,
                    rect.y + rect.height / 2 + Math.round(6 * ui), Color.WHITE);
        }

        Rectangle spin = rouletteSpinRect();
        g.setColor(game.rouletteSpinning ? new Color(84, 70, 58) : new Color(198, 94, 36));
        g.fillRoundRect(spin.x, spin.y, spin.width, spin.height, 12, 12);
        g.setFont(font(16, true));
        drawCentered(g, game.rouletteSpinning ? "КРУТИТСЯ..." : "КРУТИТЬ",
                spin.x + spin.width / 2, spin.y + spin.height / 2 + Math.round(6 * ui), Color.WHITE);

        Rectangle back = rouletteBackRect();
        g.setColor(new Color(56, 42, 34));
        g.fillRoundRect(back.x, back.y, back.width, back.height, 10, 10);
        g.setFont(font(13, false));
        drawCentered(g, "НАЗАД · E / Esc", back.x + back.width / 2,
                back.y + back.height / 2 + Math.round(5 * ui), Color.WHITE);
        g.setFont(font(11, false));
        drawCentered(g, "Красное/чёрное: 18/37 · ×2   |   зелёное: 1/37 · ×36",
                W / 2, panelY + panelH - Math.round(12 * ui), new Color(224, 214, 192));
    }

    private void drawRouletteWheel(Graphics2D g, Game game, int cx, int cy, int radius) {
        Graphics2D wheel = (Graphics2D) g.create();
        wheel.translate(cx, cy);
        wheel.rotate(game.rouletteAngle);
        float segment = (float) (Math.PI * 2.0 / 37.0);
        for (int pocket = 0; pocket < 37; pocket++) {
            Path2D.Float wedge = new Path2D.Float();
            wedge.moveTo(0, 0);
            float start = (float) (-Math.PI / 2.0 + pocket * segment);
            for (int edge = 0; edge <= 5; edge++) {
                float angle = start + segment * edge / 5f;
                wedge.lineTo((float) Math.cos(angle) * radius, (float) Math.sin(angle) * radius);
            }
            wedge.closePath();
            wheel.setColor(new Color(roulettePocketColor(pocket)));
            wheel.fill(wedge);
            wheel.setColor(new Color(245, 220, 165, 100));
            wheel.draw(wedge);
        }
        wheel.setStroke(new BasicStroke(4f * ui));
        wheel.setColor(new Color(222, 190, 112));
        wheel.drawOval(-radius, -radius, radius * 2, radius * 2);
        wheel.setColor(new Color(35, 38, 35));
        wheel.fillOval(-Math.round(radius * 0.30f), -Math.round(radius * 0.30f),
                Math.round(radius * 0.60f), Math.round(radius * 0.60f));
        wheel.setColor(new Color(222, 190, 112));
        wheel.drawOval(-Math.round(radius * 0.30f), -Math.round(radius * 0.30f),
                Math.round(radius * 0.60f), Math.round(radius * 0.60f));
        wheel.dispose();

        g.setFont(font(9, true));
        for (int pocket = 0; pocket < 37; pocket++) {
            float angle = (float) (-Math.PI / 2.0 + (pocket + 0.5f) * segment + game.rouletteAngle);
            int tx = cx + Math.round((float) Math.cos(angle) * radius * 0.82f);
            int ty = cy + Math.round((float) Math.sin(angle) * radius * 0.82f);
            drawCentered(g, String.valueOf(Game.rouletteNumberAtPocket(pocket)),
                    tx, ty + Math.round(3 * ui), Color.WHITE);
        }

        Path2D.Float pointer = new Path2D.Float();
        pointer.moveTo(cx, cy - radius + Math.round(2 * ui));
        pointer.lineTo(cx - Math.round(11 * ui), cy - radius - Math.round(18 * ui));
        pointer.lineTo(cx + Math.round(11 * ui), cy - radius - Math.round(18 * ui));
        pointer.closePath();
        g.setColor(new Color(245, 202, 97));
        g.fill(pointer);
    }

    private static Color rouletteColorAwt(Game.RouletteColor color) {
        return switch (color) {
            case RED -> new Color(181, 45, 42);
            case BLACK -> new Color(37, 43, 45);
            case GREEN -> new Color(33, 118, 72);
        };
    }

    private static int roulettePocketColor(int pocket) {
        return switch (Game.rouletteColorAtPocket(pocket)) {
            case RED -> 0xB52D2A;
            case BLACK -> 0x252B2D;
            case GREEN -> 0x217648;
        };
    }

    private static String rouletteColorName(Game.RouletteColor color) {
        return switch (color) {
            case RED -> "КРАСНОЕ";
            case BLACK -> "ЧЁРНОЕ";
            case GREEN -> "ЗЕЛЁНОЕ";
        };
    }

    // ------------------------------------------------------------------ машина

    private void drawDashboard(Graphics2D g, Game game) {
        // тёмная «торпеда» внизу экрана и руль, наклоняющийся вслед за поворотом колёс
        int dashH = Math.round(70 * ui);
        GradientPaint gp = new GradientPaint(0, H - dashH, new Color(16, 10, 7, 0), 0, H, new Color(16, 10, 7, 210));
        g.setPaint(gp);
        g.fillRect(0, H - dashH, W, dashH);

        int cx = W / 2, cy = H + Math.round(40 * ui), r = Math.round(150 * ui);
        AffineTransform old = g.getTransform();
        g.rotate(game.car.steer * 2.2f, cx, cy);
        g.setStroke(new BasicStroke(10f * ui));
        g.setColor(new Color(25, 25, 30, 235));
        g.drawOval(cx - r, cy - r, r * 2, r * 2);
        g.setStroke(new BasicStroke(8f * ui));
        g.drawLine(cx - r, cy, cx + r, cy);
        g.setTransform(old);
    }

    private void drawSpeedometer(Graphics2D g, Game game) {
        int r = Math.round(62 * ui);
        int cx = W - r - Math.round(34 * ui), cy = H - r - Math.round(40 * ui);
        g.setColor(new Color(22, 15, 11, 205));
        g.fillOval(cx - r, cy - r, r * 2, r * 2);
        g.setColor(HUD_EDGE);
        g.setStroke(new BasicStroke(2f * ui));
        g.drawOval(cx - r, cy - r, r * 2, r * 2);
        g.setStroke(new BasicStroke(5f * ui, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(222, 172, 118, 65));
        g.drawArc(cx - r + 8, cy - r + 8, (r - 8) * 2, (r - 8) * 2, 210, -240);

        float kmh = Math.abs(game.car.speed) * 3.6f;
        float frac = Math.min(1f, kmh / 130f);
        g.setColor(frac > 0.8f ? HUD_DANGER : HUD_ACCENT);
        g.drawArc(cx - r + 8, cy - r + 8, (r - 8) * 2, (r - 8) * 2, 210, -Math.round(240 * frac));

        double a = Math.toRadians(210 - 240 * frac);
        g.setStroke(new BasicStroke(3f * ui, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(255, 232, 190));
        g.drawLine(cx, cy, cx + (int) (Math.cos(a) * (r - 16)), cy - (int) (Math.sin(a) * (r - 16)));

        g.setFont(font(22, true));
        drawCentered(g, String.valueOf(Math.round(kmh)), cx, cy + Math.round(30 * ui), HUD_TEXT);
        g.setFont(font(11, false));
        drawCentered(g, game.car.speed < -0.5f ? "R  км/ч" : "км/ч", cx, cy + Math.round(44 * ui), new Color(236, 208, 162));

        // топливо
        int bw = Math.round(r * 2), bh = Math.round(12 * ui);
        int bx = cx - r, by = cy + r + Math.round(8 * ui);
        float fuel = game.car.fuel / game.car.model.maxFuel;
        g.setColor(new Color(0, 0, 0, 160));
        g.fillRoundRect(bx - 2, by - 2, bw + 4, bh + 4, 8, 8);
        g.setColor(fuel < 0.2f ? HUD_DANGER : new Color(214, 142, 52));
        g.fillRoundRect(bx, by, Math.round(bw * fuel), bh, 6, 6);
        g.setFont(font(10, true));
        drawShadow(g, "Топливо " + Math.round(game.car.fuel), bx + 5, by + bh - 2, Color.WHITE);
        if (!World.nearRoad(game.car.x, game.car.z, 4.7f) && game.world.isForest(game.car.x, game.car.z)) {
            g.setFont(font(11, true));
            drawCentered(g, "ГРЯЗЬ · скорость снижена", cx, cy - r - Math.round(10 * ui),
                    new Color(230, 185, 125));
        }
    }

    // ------------------------------------------------------------------ инвентарь

    private void drawInventory(Graphics2D g, Game game, int mx, int my) {
        g.setColor(new Color(8, 4, 3, 145));
        g.fillRect(0, 0, W, H);

        float slot = 64 * ui, gap = 8 * ui, title = 46 * ui;
        float pw = COLS * slot + (COLS + 1) * gap;
        float ph = ROWS * slot + (ROWS + 1) * gap + title + 40 * ui;
        int px = Math.round((W - pw) / 2f), py = Math.round((H - ph) / 2f);
        g.setColor(HUD_PANEL_LIGHT);
        g.fillRoundRect(px, py, Math.round(pw), Math.round(ph), 18, 18);
        g.setColor(HUD_EDGE);
        g.setStroke(new BasicStroke(2f));
        g.drawRoundRect(px, py, Math.round(pw), Math.round(ph), 18, 18);

        g.setFont(fontItalic(22, true));
        drawShadow(g, "Инвентарь", px + Math.round(18 * ui), py + Math.round(32 * ui), HUD_ACCENT);

        int hover = -1;
        for (int i = 0; i < game.inventory.slots.length; i++) {
            Rectangle r = slotRect(i, true);
            if (r.contains(mx, my)) hover = i;
            drawSlot(g, game, i, r, i == game.selected, false);
        }
        drawEquipmentSlot(g, game, px + Math.round(pw) - Math.round(47 * ui), py + Math.round(7 * ui));

        g.setFont(font(12, false));
        drawShadow(g, "Металлоискатель — снаряжение [G]   Q — выбросить   I — закрыть",
                px + Math.round(14 * ui), py + Math.round(ph) - Math.round(14 * ui), new Color(232, 214, 190));

        // подсказка с названием
        if (hover >= 0 && game.inventory.slots[hover] != null && game.dragFrom < 0) {
            ItemStack s = game.inventory.slots[hover];
            String text = s.type.title + (s.count > 1 ? " ×" + s.count : "");
            g.setFont(font(14, true));
            int tw = g.getFontMetrics().stringWidth(text) + 16;
            g.setColor(new Color(0, 0, 0, 220));
            g.fillRoundRect(mx + 14, my + 10, tw, Math.round(26 * ui), 8, 8);
            drawShadow(g, text, mx + 22, my + 10 + Math.round(18 * ui), Color.WHITE);
        }
        // перетаскиваемый предмет
        if (game.dragFrom >= 0 && !game.dragFromTrunk && game.inventory.slots[game.dragFrom] != null) {
            int sz = Math.round(slot);
            drawItemIcon(g, game.inventory.slots[game.dragFrom], new Rectangle(mx - sz / 2, my - sz / 2, sz, sz));
        }
    }

    private Rectangle storageBagSlotRect(int index) {
        float slot = 54 * ui, gap = 7 * ui;
        int x0 = W / 2 - Math.round(325 * ui);
        int top = H / 2 - Math.round(150 * ui);
        return new Rectangle(x0 + Math.round(15 * ui) + Math.round(index * (slot + gap)),
                top + Math.round(64 * ui), Math.round(slot), Math.round(slot));
    }

    private Rectangle storageTrunkSlotRect(int index) {
        float slot = 46 * ui, gap = 6 * ui;
        int x0 = W / 2 + Math.round(5 * ui);
        int top = H / 2 - Math.round(150 * ui);
        int col = index % TRUNK_COLS, row = index / TRUNK_COLS;
        return new Rectangle(x0 + Math.round(15 * ui) + Math.round(col * (slot + gap)),
                top + Math.round(52 * ui) + Math.round(row * (slot + gap)),
                Math.round(slot), Math.round(slot));
    }

    private void drawTrunk(Graphics2D g, Game game, int mx, int my) {
        g.setColor(new Color(8, 4, 3, 190));
        g.fillRect(0, 0, W, H);
        int top = H / 2 - Math.round(150 * ui);
        int left = W / 2 - Math.round(325 * ui);
        int right = W / 2 + Math.round(5 * ui);
        g.setColor(HUD_PANEL_LIGHT);
        g.fillRoundRect(left, top, Math.round(280 * ui), Math.round(166 * ui), 16, 16);
        g.fillRoundRect(right, top, Math.round(300 * ui), Math.round(300 * ui), 16, 16);
        g.setColor(HUD_EDGE);
        g.setStroke(new BasicStroke(1.5f));
        g.drawRoundRect(left, top, Math.round(280 * ui), Math.round(166 * ui), 16, 16);
        g.drawRoundRect(right, top, Math.round(300 * ui), Math.round(300 * ui), 16, 16);
        g.setFont(fontItalic(20, true));
        drawShadow(g, "Рюкзак · 4 предмета", left + Math.round(14 * ui), top + Math.round(28 * ui), HUD_ACCENT);
        drawShadow(g, "Багажник", right + Math.round(14 * ui), top + Math.round(28 * ui), HUD_ACCENT);
        drawEquipmentSlot(g, game, left + Math.round(235 * ui), top + Math.round(7 * ui));
        g.setFont(font(12, false));
        drawShadow(g, game.inventory.totalUnits() + "/4 занято", left + Math.round(15 * ui),
                top + Math.round(147 * ui), new Color(224, 208, 186));

        for (int i = 0; i < game.inventory.slots.length; i++) {
            Rectangle rect = storageBagSlotRect(i);
            drawSlot(g, game, game.inventory, i, rect, false);
        }
        for (int i = 0; i < game.car.trunk.slots.length; i++) {
            Rectangle rect = storageTrunkSlotRect(i);
            drawSlot(g, game, game.car.trunk, i, rect, false);
        }
        g.setFont(font(14, false));
        drawCentered(g, "Перетащите предметы между панелями · E или Esc — закрыть · V — сесть в машину",
                W / 2, top + Math.round(330 * ui), new Color(235, 235, 240));
        if (game.dragFrom >= 0) {
            ItemStack dragged = game.dragFromTrunk
                    ? game.car.trunk.slots[game.dragFrom] : game.inventory.slots[game.dragFrom];
            if (dragged != null) {
                int size = Math.round(54 * ui);
                drawItemIcon(g, dragged, new Rectangle(mx - size / 2, my - size / 2, size, size));
            }
        }
    }

    private void drawEquipmentSlot(Graphics2D g, Game game, int x, int y) {
        Rectangle rect = new Rectangle(x, y, Math.round(36 * ui), Math.round(36 * ui));
        g.setColor(new Color(20, 14, 11, 225));
        g.fillRoundRect(rect.x, rect.y, rect.width, rect.height, 8, 8);
        if (game.inventory.equipment != null) drawItemIcon(g, game.inventory.equipment, rect);
        g.setColor(new Color(214, 150, 92, 120));
        g.drawRoundRect(rect.x, rect.y, rect.width, rect.height, 8, 8);
    }

    // ------------------------------------------------------------------ пауза

    private void drawPause(Graphics2D g) {
        g.setColor(new Color(9, 5, 3, 195));
        g.fillRect(0, 0, W, H);
        int cx = W / 2, y = H / 2 - Math.round(150 * ui);
        hazardStrip(g, cx - Math.round(270 * ui), y - Math.round(76 * ui),
                Math.round(540 * ui), Math.round(9 * ui));
        drawSkull(g, cx, y - Math.round(34 * ui), Math.round(43 * ui));
        g.setFont(fontItalic(60, true));
        drawCentered(g, "OPENLAND", cx, y + Math.round(42 * ui), HUD_ACCENT);
        g.setFont(fontItalic(16, true));
        drawCentered(g, "DEATH RALLY STYLE", cx, y + Math.round(68 * ui), HUD_DANGER);
        g.setFont(font(20, false));
        drawCentered(g, "Кликните мышью, чтобы играть", cx, y + Math.round(102 * ui), new Color(255, 214, 130));

        String[] lines = {
                "W A S D — движение / газ, тормоз и руль в машине",
                "Мышь (или стрелки) — осмотр      Shift — бег      Пробел — прыжок / ручник",
                "ЛКМ — выстрел из мушкета · бесконечные патроны",
                "G — металлоискатель      E — подобрать / магазин / багажник",
                "V — сесть в машину рядом с ней; в машине E — выйти",
                "I или Tab — инвентарь      1–4 или колесо — выбор слота",
                "Рядом с машиной: E — багажник, V — сесть; в багажнике перетаскивайте мышью",
                "F — использовать предмет (яблоко, аптечка, канистра)      Q — выбросить",
                "Esc — пауза / закрыть инвентарь"
        };
        g.setFont(font(16, false));
        int ly = y + Math.round(148 * ui);
        for (String l : lines) {
            drawCentered(g, l, cx, ly, new Color(238, 226, 208));
            ly += Math.round(28 * ui);
        }
        hazardStrip(g, cx - Math.round(270 * ui), y + Math.round(412 * ui),
                Math.round(540 * ui), Math.round(5 * ui));
    }

    /** Простая векторная «афишная» эмблема-череп. */
    private void drawSkull(Graphics2D g, int cx, int cy, int size) {
        int s = size;
        g.setColor(new Color(10, 6, 4, 210));
        g.fillOval(cx - s / 2 + 3, cy - s / 2 + 4, s, s);
        g.setColor(new Color(226, 204, 168));
        g.fillOval(cx - s / 2, cy - s / 2, s, s);
        g.fillRoundRect(cx - Math.round(s * 0.34f), cy - Math.round(s * 0.04f),
                Math.round(s * 0.68f), Math.round(s * 0.62f), Math.round(s * 0.18f), Math.round(s * 0.18f));
        g.setColor(new Color(26, 16, 12));
        g.fillOval(cx - Math.round(s * 0.31f), cy - Math.round(s * 0.18f),
                Math.round(s * 0.25f), Math.round(s * 0.23f));
        g.fillOval(cx + Math.round(s * 0.06f), cy - Math.round(s * 0.18f),
                Math.round(s * 0.25f), Math.round(s * 0.23f));
        Path2D.Float nose = new Path2D.Float();
        nose.moveTo(cx, cy + Math.round(s * 0.02f));
        nose.lineTo(cx - Math.round(s * 0.09f), cy + Math.round(s * 0.20f));
        nose.lineTo(cx + Math.round(s * 0.09f), cy + Math.round(s * 0.20f));
        nose.closePath();
        g.fill(nose);
        g.setColor(new Color(226, 204, 168));
        for (int i = -2; i <= 2; i++) {
            g.fillRect(cx + Math.round(i * s * 0.12f) - Math.round(s * 0.035f),
                    cy + Math.round(s * 0.26f), Math.round(s * 0.07f), Math.round(s * 0.18f));
        }
    }

    // ------------------------------------------------------------------ утилиты

    private Font font(float size, boolean bold) {
        int px = Math.max(1, Math.round(size * ui));
        int style = bold ? Font.BOLD : Font.PLAIN;
        int key = (px << 3) | style;
        Font cached = fontCache.get(key);
        if (cached == null) {
            cached = new Font(Font.SANS_SERIF, style, px);
            fontCache.put(key, cached);
        }
        return cached;
    }

    private Font fontItalic(float size, boolean bold) {
        int px = Math.max(1, Math.round(size * ui));
        int style = (bold ? Font.BOLD : Font.PLAIN) | Font.ITALIC;
        int key = (px << 3) | style;
        Font cached = fontCache.get(key);
        if (cached == null) {
            cached = new Font(Font.SANS_SERIF, style, px);
            fontCache.put(key, cached);
        }
        return cached;
    }

    /** Предупреждающая полоса «аварийной разметки» в духе Death Rally. */
    private void hazardStrip(Graphics2D g, int x, int y, int w, int h) {
        if (w <= 0 || h <= 0) return;
        Shape old = g.getClip();
        g.clipRect(x, y, w, h);
        g.setColor(new Color(18, 13, 10));
        g.fillRect(x, y, w, h);
        g.setColor(new Color(214, 120, 34));
        int step = Math.max(8, h * 2);
        for (int sx = x - h * 2; sx < x + w + h * 2; sx += step) {
            Path2D.Float stripe = new Path2D.Float();
            stripe.moveTo(sx, y + h);
            stripe.lineTo(sx + h, y);
            stripe.lineTo(sx + h + step * 0.42f, y);
            stripe.lineTo(sx + step * 0.42f, y + h);
            stripe.closePath();
            g.fill(stripe);
        }
        g.setClip(old);
    }

    private void drawShadow(Graphics2D g, String s, int x, int y, Color c) {
        if (g.getFont().getSize() >= 15) {
            g.setColor(new Color(0, 0, 0, Math.min(200, c.getAlpha())));
            g.drawString(s, x + 1, y + 1);
        }
        g.setColor(c);
        g.drawString(s, x, y);
    }

    private void drawCentered(Graphics2D g, String s, int cx, int y, Color c) {
        int w = g.getFontMetrics().stringWidth(s);
        drawShadow(g, s, cx - w / 2, y, c);
    }
}
