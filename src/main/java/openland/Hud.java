package openland;

import java.awt.*;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;

/** 2D-интерфейс поверх 3D-картинки: прицел, полосы, хотбар, инвентарь, спидометр, подсказки. */
final class Hud {
    static final int COLS = 4, ROWS = 1;
    private static final int TRUNK_COLS = 5, TRUNK_ROWS = 4, TRUNK_SLOT_OFFSET = 100;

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
                : game.hitMarkerTimer > 0f ? new Color(255, 165, 90)
                : game.targetItem != null ? new Color(255, 230, 90) : new Color(255, 255, 255, 220);
        g.setColor(crosshair);
        g.drawLine(cx - s, cy, cx + s, cy);
        g.drawLine(cx, cy - s, cx, cy + s);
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
        bar(g, x, y, bw, bh, game.player.health / 100f, new Color(214, 64, 64), "Здоровье");
        bar(g, x, y + Math.round(26 * ui), bw, bh, game.player.hunger / 100f, new Color(230, 150, 40), "Сытость");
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
        g.setColor(new Color(20, 22, 28, 190));
        g.fillRoundRect(r.x, r.y, r.width, r.height, 10, 10);
        ItemStack s = inventory.slots[index];
        boolean draggingThisSlot = game.dragFrom == index && (inventory == game.inventory
                ? game.inventoryOpen || game.trunkOpen && !game.dragFromTrunk
                : game.trunkOpen && game.dragFromTrunk);
        if (s != null && !draggingThisSlot) drawItemIcon(g, s, r);
        g.setStroke(new BasicStroke(selected ? 3f : 1.5f));
        g.setColor(selected ? new Color(255, 210, 70) : new Color(255, 255, 255, 70));
        g.drawRoundRect(r.x, r.y, r.width, r.height, 10, 10);
    }

    private void drawItemIcon(Graphics2D g, ItemStack s, Rectangle r) {
        int pad = Math.round(r.width * 0.2f);
        int sz = r.width - pad * 2;
        Color c = new Color(s.type.color);
        g.setColor(c);
        g.fillRoundRect(r.x + pad, r.y + pad, sz, sz, 8, 8);
        g.setColor(c.darker().darker());
        g.setStroke(new BasicStroke(2f));
        g.drawRoundRect(r.x + pad, r.y + pad, sz, sz, 8, 8);
        g.setFont(font(r.width * 0.34f / ui, true));
        String letter = s.type.title.substring(0, 1);
        FontMetrics fm = g.getFontMetrics();
        g.setColor(isLight(c) ? new Color(30, 30, 30) : Color.WHITE);
        g.drawString(letter, r.x + (r.width - fm.stringWidth(letter)) / 2, r.y + (r.height + fm.getAscent() - fm.getDescent()) / 2);
        if (s.count > 1) {
            g.setFont(font(13, true));
            String n = String.valueOf(s.count);
            FontMetrics f2 = g.getFontMetrics();
            drawShadow(g, n, r.x + r.width - f2.stringWidth(n) - 4, r.y + r.height - 4, Color.WHITE);
        }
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
        g.setColor(new Color(20, 34, 28, 190));
        g.fillRoundRect(x, y, Math.round(135 * ui), Math.round(34 * ui), 10, 10);
        g.setFont(font(18, true));
        drawCentered(g, "$" + game.cash, x + Math.round(67 * ui), y + Math.round(23 * ui), new Color(180, 240, 150));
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
        g.setColor(new Color(10, 15, 20, 205));
        g.fillRect(0, 0, W, H);
        int cx = W / 2, top = H / 2 - Math.round(170 * ui);
        g.setFont(font(30, true));
        drawCentered(g, "МАГАЗИН НАХОДОК И ГАРАЖ", cx, top, Color.WHITE);
        g.setFont(font(20, true));
        drawCentered(g, "Баланс: $" + game.cash, cx, top + Math.round(42 * ui), new Color(180, 240, 150));

        int sellCount = 0, sellTotal = 0;
        for (ItemStack stack : game.inventory.slots) {
            if (stack != null && stack.type.sellValue > 0) {
                sellCount += stack.count;
                sellTotal += stack.count * stack.type.sellValue;
            }
        }
        VehicleModel next = game.car.model.next();
        g.setFont(font(17, false));
        drawCentered(g, "Ваша машина: " + game.car.model.title, cx, top + Math.round(86 * ui), Color.WHITE);
        drawCentered(g, "[1] Продать находки (" + sellCount + " шт.)  +$" + sellTotal,
                cx, top + Math.round(124 * ui), new Color(255, 225, 145));
        if (next == null) {
            drawCentered(g, "[2] Уже куплена лучшая машина", cx, top + Math.round(160 * ui), Color.LIGHT_GRAY);
        } else {
            int forestSpeed = Math.round(next.maxForward * next.forestSpeedFactor * 3.6f);
            drawCentered(g, "[2] Купить " + next.title + "  —  $" + next.price
                            + "  ·  лес до " + forestSpeed + " км/ч",
                    cx, top + Math.round(160 * ui), Color.WHITE);
        }
        drawCentered(g, "[3] Рулетка у магазина",
                cx, top + Math.round(198 * ui), new Color(235, 190, 110));
        g.setFont(font(14, false));
        drawCentered(g, "Находки продаются только здесь · E или Esc — закрыть",
                cx, top + Math.round(232 * ui), new Color(220, 220, 225));
    }

    private void drawRoulette(Graphics2D g, Game game) {
        g.setColor(new Color(5, 10, 14, 220));
        g.fillRect(0, 0, W, H);
        int panelX = W / 2 - Math.round(470 * ui), panelY = H / 2 - Math.round(230 * ui);
        int panelW = Math.round(940 * ui), panelH = Math.round(460 * ui);
        g.setColor(new Color(31, 39, 43, 245));
        g.fillRoundRect(panelX, panelY, panelW, panelH, 22, 22);
        g.setColor(new Color(218, 183, 103, 180));
        g.setStroke(new BasicStroke(2f * ui));
        g.drawRoundRect(panelX, panelY, panelW, panelH, 22, 22);

        g.setFont(font(27, true));
        drawCentered(g, "РУЛЕТКА У МАГАЗИНА", W / 2, panelY + Math.round(43 * ui), Color.WHITE);
        g.setFont(font(15, false));
        drawCentered(g, "Баланс: $" + game.cash, W / 2, panelY + Math.round(70 * ui),
                new Color(180, 238, 155));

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
        g.setColor(game.rouletteSpinning ? new Color(82, 88, 85) : new Color(194, 150, 66));
        g.fillRoundRect(spin.x, spin.y, spin.width, spin.height, 12, 12);
        g.setFont(font(16, true));
        drawCentered(g, game.rouletteSpinning ? "КРУТИТСЯ..." : "КРУТИТЬ",
                spin.x + spin.width / 2, spin.y + spin.height / 2 + Math.round(6 * ui), Color.WHITE);

        Rectangle back = rouletteBackRect();
        g.setColor(new Color(58, 65, 69));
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
        GradientPaint gp = new GradientPaint(0, H - dashH, new Color(10, 10, 14, 0), 0, H, new Color(10, 10, 14, 200));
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
        g.setColor(new Color(0, 0, 0, 160));
        g.fillOval(cx - r, cy - r, r * 2, r * 2);
        g.setStroke(new BasicStroke(5f * ui, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(255, 255, 255, 70));
        g.drawArc(cx - r + 8, cy - r + 8, (r - 8) * 2, (r - 8) * 2, 210, -240);

        float kmh = Math.abs(game.car.speed) * 3.6f;
        float frac = Math.min(1f, kmh / 130f);
        g.setColor(frac > 0.8f ? new Color(255, 110, 70) : new Color(90, 210, 255));
        g.drawArc(cx - r + 8, cy - r + 8, (r - 8) * 2, (r - 8) * 2, 210, -Math.round(240 * frac));

        double a = Math.toRadians(210 - 240 * frac);
        g.setStroke(new BasicStroke(3f * ui, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(Color.WHITE);
        g.drawLine(cx, cy, cx + (int) (Math.cos(a) * (r - 16)), cy - (int) (Math.sin(a) * (r - 16)));

        g.setFont(font(22, true));
        drawCentered(g, String.valueOf(Math.round(kmh)), cx, cy + Math.round(30 * ui), Color.WHITE);
        g.setFont(font(11, false));
        drawCentered(g, game.car.speed < -0.5f ? "R  км/ч" : "км/ч", cx, cy + Math.round(44 * ui), new Color(255, 255, 255, 170));

        // топливо
        int bw = Math.round(r * 2), bh = Math.round(12 * ui);
        int bx = cx - r, by = cy + r + Math.round(8 * ui);
        float fuel = game.car.fuel / game.car.model.maxFuel;
        g.setColor(new Color(0, 0, 0, 160));
        g.fillRoundRect(bx - 2, by - 2, bw + 4, bh + 4, 8, 8);
        g.setColor(fuel < 0.2f ? new Color(230, 70, 60) : new Color(120, 200, 90));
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
        g.setColor(new Color(0, 0, 0, 120));
        g.fillRect(0, 0, W, H);

        float slot = 64 * ui, gap = 8 * ui, title = 46 * ui;
        float pw = COLS * slot + (COLS + 1) * gap;
        float ph = ROWS * slot + (ROWS + 1) * gap + title + 40 * ui;
        int px = Math.round((W - pw) / 2f), py = Math.round((H - ph) / 2f);
        g.setColor(new Color(28, 31, 40, 235));
        g.fillRoundRect(px, py, Math.round(pw), Math.round(ph), 18, 18);
        g.setColor(new Color(255, 255, 255, 60));
        g.setStroke(new BasicStroke(2f));
        g.drawRoundRect(px, py, Math.round(pw), Math.round(ph), 18, 18);

        g.setFont(font(22, true));
        drawShadow(g, "Инвентарь", px + Math.round(18 * ui), py + Math.round(32 * ui), Color.WHITE);

        int hover = -1;
        for (int i = 0; i < game.inventory.slots.length; i++) {
            Rectangle r = slotRect(i, true);
            if (r.contains(mx, my)) hover = i;
            drawSlot(g, game, i, r, i == game.selected, false);
        }
        drawEquipmentSlot(g, game, px + Math.round(pw) - Math.round(47 * ui), py + Math.round(7 * ui));

        g.setFont(font(12, false));
        drawShadow(g, "Металлоискатель — снаряжение [G]   Q — выбросить   I — закрыть",
                px + Math.round(14 * ui), py + Math.round(ph) - Math.round(14 * ui), new Color(255, 255, 255, 190));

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
        g.setColor(new Color(10, 15, 20, 205));
        g.fillRect(0, 0, W, H);
        int top = H / 2 - Math.round(150 * ui);
        int left = W / 2 - Math.round(325 * ui);
        int right = W / 2 + Math.round(5 * ui);
        g.setColor(new Color(28, 31, 40, 240));
        g.fillRoundRect(left, top, Math.round(280 * ui), Math.round(166 * ui), 16, 16);
        g.fillRoundRect(right, top, Math.round(300 * ui), Math.round(300 * ui), 16, 16);
        g.setFont(font(20, true));
        drawShadow(g, "Рюкзак · 4 предмета", left + Math.round(14 * ui), top + Math.round(28 * ui), Color.WHITE);
        drawShadow(g, "Багажник", right + Math.round(14 * ui), top + Math.round(28 * ui), Color.WHITE);
        drawEquipmentSlot(g, game, left + Math.round(235 * ui), top + Math.round(7 * ui));
        g.setFont(font(12, false));
        drawShadow(g, game.inventory.totalUnits() + "/4 занято", left + Math.round(15 * ui),
                top + Math.round(147 * ui), new Color(220, 220, 225));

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
        g.setColor(new Color(15, 18, 24, 220));
        g.fillRoundRect(rect.x, rect.y, rect.width, rect.height, 8, 8);
        if (game.inventory.equipment != null) drawItemIcon(g, game.inventory.equipment, rect);
        g.setColor(new Color(255, 255, 255, 100));
        g.drawRoundRect(rect.x, rect.y, rect.width, rect.height, 8, 8);
    }

    // ------------------------------------------------------------------ пауза

    private void drawPause(Graphics2D g) {
        g.setColor(new Color(0, 0, 0, 165));
        g.fillRect(0, 0, W, H);
        int cx = W / 2, y = H / 2 - Math.round(150 * ui);
        g.setFont(font(54, true));
        drawCentered(g, "OPENLAND", cx, y, new Color(255, 255, 255));
        g.setFont(font(20, false));
        drawCentered(g, "Кликните мышью, чтобы играть", cx, y + Math.round(44 * ui), new Color(255, 220, 110));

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
        int ly = y + Math.round(100 * ui);
        for (String l : lines) {
            drawCentered(g, l, cx, ly, new Color(235, 235, 240));
            ly += Math.round(28 * ui);
        }
    }

    // ------------------------------------------------------------------ утилиты

    private Font font(float size, boolean bold) {
        return new Font(Font.SANS_SERIF, bold ? Font.BOLD : Font.PLAIN, Math.round(size * ui));
    }

    private void drawShadow(Graphics2D g, String s, int x, int y, Color c) {
        g.setColor(new Color(0, 0, 0, Math.min(200, c.getAlpha())));
        g.drawString(s, x + 1, y + 1);
        g.setColor(c);
        g.drawString(s, x, y);
    }

    private void drawCentered(Graphics2D g, String s, int cx, int y, Color c) {
        int w = g.getFontMetrics().stringWidth(s);
        drawShadow(g, s, cx - w / 2, y, c);
    }
}
