package troy.autofish;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

/**
 * The XPlus Autofish menu, laid out like the B.E.R.S.E.R.K menu: gradient title, header buttons, tabs,
 * scrolling content (module cards / rows), and a footer that shows what you are hovering.
 *
 * The mouse button is polled straight from GLFW and everything is drawn with fill() / text(), so the screen
 * does not depend on Screen input method signatures, which change between Minecraft versions.
 * ESC closes it like any other screen. Scroll with the mouse wheel; hold SHIFT while clicking - / + for x10 steps.
 */
public final class FishScreen extends Screen {
    private record Hit(int x, int y, int w, int h, Runnable r) {
        boolean in(double a, double b) {
            return a >= x && a < x + w && b >= y && b < y + h;
        }
    }

    private record Mod(String name, String desc, String[] glyph, BooleanSupplier get, Consumer<Boolean> set) {}

    private record Num(String label, String desc, String unit, IntSupplier get, IntConsumer set, int min, int max, int step) {}

    private static final String[] TABS = {"MODS", "STATS", "COINS", "TIMERS", "SETTINGS"};

    private final List<Hit> hits = new ArrayList<>();
    private final List<Mod> mods = new ArrayList<>();
    private final List<Num> nums = new ArrayList<>();
    private final int[] scroll = new int[TABS.length];

    private Hit clearHit = null;
    private boolean confirmClear = false;
    private boolean wasDown = false;
    private String hoverDesc = "";
    private int tab = 0;
    private int mx, my, vy0, vy1;

    public FishScreen() {
        super(Component.literal("XPlus Autofish"));
        buildMods();
        buildNums();
    }

    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void removed() {
        Config.save();
        Stats.save();
        Earn.save();
    }

    /** Mouse wheel (no @Override on purpose: if a version changes the signature the wheel just stops working). */
    public boolean mouseScrolled(double x, double y, double sx, double sy) {
        scroll[tab] -= (int) Math.round(sy * 18);
        return true;
    }

    // ------------------------------------------------------------------ model

    private void buildMods() {
        mods.add(new Mod("Autofish", "Master switch: reels in every bite and recasts.", Ui.FISH, () -> Config.I.enabled, v -> Config.I.enabled = v));
        mods.add(new Mod("Persistent", "Casts again whenever a rod is in hand and no hook is out. 3 s with water around (see SETTINGS).", Ui.LOOP, () -> Config.I.persistent, v -> Config.I.persistent = v));
        mods.add(new Mod("Break Guard", "Pauses when the rod is about to break.", Ui.SHIELD, () -> Config.I.breakProtection, v -> Config.I.breakProtection = v));
        mods.add(new Mod("Arm Swing", "Show the swing animation when the mod uses the rod.", Ui.BOLT, () -> Config.I.armSwing, v -> Config.I.armSwing = v));
        mods.add(new Mod("Fortune HUD", "Show your fishing fortune (from the tab list) on screen.", Ui.EYE, () -> Config.I.hudFortune, v -> Config.I.hudFortune = v));
        mods.add(new Mod("Stats HUD", "Small box with Sea Orbs and Raw Cod for the last 3 minutes and 1 hour.", Ui.SCREEN, () -> Config.I.hudStats, v -> Config.I.hudStats = v));
        mods.add(new Mod("Coins HUD", "Box with fishing / mining / dungeons / farming coins (3m / 10m / 1h) and sack timers.", Ui.COIN, () -> Config.I.hudCoins, v -> Config.I.hudCoins = v));
    }

    private void buildNums() {
        nums.add(new Num("Reel delay", "Wait after a bite before reeling in. 0 = instant.", "ms", () -> Config.I.reelDelayMs, v -> Config.I.reelDelayMs = v, 0, 1000, 10));
        nums.add(new Num("Recast delay", "Wait after reeling before casting again. 0 = instant.", "ms", () -> Config.I.recastDelayMs, v -> Config.I.recastDelayMs = v, 0, 2000, 10));
        nums.add(new Num("Persistent wait (water)", "Seconds before recasting when water is around and a rod is in hand.", "s", () -> Config.I.persistentSecs, v -> Config.I.persistentSecs = v, 1, 10, 1));
        nums.add(new Num("Persistent wait (no water)", "Seconds before recasting when no water was found nearby.", "s", () -> Config.I.noWaterSecs, v -> Config.I.noWaterSecs = v, 1, 30, 1));
        nums.add(new Num("Reel retries", "Extra reel attempts when the hook is still out after reeling.", "", () -> Config.I.reelRetries, v -> Config.I.reelRetries = v, 0, 5, 1));
        nums.add(new Num("Water search radius", "Blocks around you searched for water (Persistent mode).", "", () -> Config.I.waterRadius, v -> Config.I.waterRadius = v, 2, 12, 1));
    }

    // ------------------------------------------------------------------ render

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        mx = mouseX;
        my = mouseY;
        hits.clear();
        clearHit = null;
        hoverDesc = "";
        int gw = this.width, gh = this.height;
        long now = System.currentTimeMillis();

        g.fill(0, 0, gw, gh, 0xA0030A0E);

        int pw = Math.min(388, gw - 12), ph = Math.min(244, gh - 12);
        int px = (gw - pw) / 2, py = (gh - ph) / 2;

        int pulse = (int) (10 + 8 * Math.sin(now / 420.0));
        for (int i = 5; i >= 1; i--) Ui.rr(g, px - i, py - i, pw + 2 * i, ph + 2 * i, Ui.alpha(Ui.ACCENT, Math.max(3, pulse * (6 - i) / 3)));
        Ui.rr(g, px, py, pw, ph, Ui.PANEL);
        Ui.border(g, px, py, pw, ph, Ui.LINE);
        for (int i = 0; i < pw; i += 2) {
            float wave = (float) (0.5 + 0.5 * Math.sin(now / 450.0 - i * 0.035));
            g.fill(px + i, py, Math.min(px + i + 2, px + pw), py + 2, Ui.lerp(Ui.ACCENT, Ui.ACCENT2, wave));
        }

        // ---- header
        vy0 = 0;
        vy1 = gh;
        Ui.glyph(g, Ui.FISH, px + 8, py + 7, 2, Ui.ACCENT);
        String title = "XPLUS AUTOFISH";
        int tx = px + 28;
        for (int i = 0; i < title.length(); i++) {
            String ch = String.valueOf(title.charAt(i));
            Ui.text(g, ch, tx, py + 8, Ui.lerp(Ui.ACCENT, Ui.ACCENT2, (float) i / (title.length() - 1)));
            tx += Ui.tw(ch) + 2;
        }
        Ui.text(g, "v3.0", tx + 4, py + 9, Ui.DIM);

        int closeX = px + pw - 22, onX = closeX - 54;
        boolean on = Config.I.enabled;
        button(g, onX, py + 7, 50, 14, on ? "ON" : "OFF", on ? 0xFF1F8F52 : 0xFF4B5A63, () -> {
            Config.I.enabled = !Config.I.enabled;
            Config.save();
        });
        button(g, closeX, py + 7, 14, 14, "x", Ui.CARD_HI, () -> Scr.set(Minecraft.getInstance(), null));

        // ---- tabs
        int tabW = (pw - 16 - 2 * (TABS.length - 1)) / TABS.length;
        for (int i = 0; i < TABS.length; i++) {
            final int idx = i;
            int x = px + 8 + i * (tabW + 2), y = py + 28;
            boolean sel = tab == i;
            boolean hov = in(mx, my, x, y, tabW, 14);
            Ui.rr(g, x, y, tabW, 14, sel ? Ui.CARD_HI : (hov ? Ui.CARD : Ui.CARD_ALT));
            Ui.ctext(g, TABS[i], x + tabW / 2, y + 3, sel ? Ui.TEXT : Ui.DIM);
            if (sel) g.fill(x + 2, y + 13, x + tabW - 2, y + 14, Ui.ACCENT);
            hits.add(new Hit(x, y, tabW, 14, () -> tab = idx));
        }
        g.fill(px + 8, py + 44, px + pw - 8, py + 45, Ui.LINE);

        // ---- content
        int cx = px + 8, cy = py + 48, cw = pw - 16, ch = ph - 48 - 20;
        vy0 = cy;
        vy1 = cy + ch;
        g.enableScissor(cx, cy, cx + cw, cy + ch);
        int contentH = switch (tab) {
            case 0 -> drawMods(g, cx, cy, cw);
            case 1 -> drawStats(g, cx, cy, cw);
            case 2 -> drawCoins(g, cx, cy, cw);
            case 3 -> drawTimers(g, cx, cy, cw);
            default -> drawSettings(g, cx, cy, cw);
        };
        g.disableScissor();
        int maxS = Math.max(0, contentH - ch);
        scroll[tab] = Math.max(0, Math.min(scroll[tab], maxS));
        if (maxS > 0) {
            int barH = Math.max(14, ch * ch / contentH);
            int barY = cy + (int) ((long) (ch - barH) * scroll[tab] / maxS);
            g.fill(cx + cw + 2, cy, cx + cw + 4, cy + ch, Ui.CARD);
            g.fill(cx + cw + 2, barY, cx + cw + 4, barY + barH, Ui.ACCENT);
        }

        // ---- footer
        vy0 = 0;
        vy1 = gh;
        int fy = py + ph - 15;
        g.fill(px + 8, fy - 3, px + pw - 8, fy - 2, Ui.LINE);
        String foot = hoverDesc.isEmpty()
                ? "Autofish " + Engine.status(Minecraft.getInstance()) + "   |   Fortune " + Fortune.label() + "   |   Shift + click = x10 steps"
                : hoverDesc;
        int maxW = pw - 20;
        while (foot.length() > 3 && Ui.tw(foot) > maxW) foot = foot.substring(0, foot.length() - 2);
        Ui.text(g, foot, px + 10, fy, hoverDesc.isEmpty() ? Ui.DIM : Ui.TEXT);

        handleMouse();
    }

    // ------------------------------------------------------------------ MODS

    private int drawMods(GuiGraphicsExtractor g, int cx, int cy, int cw) {
        int cols = 3, gap = 6;
        int cardW = (cw - (cols - 1) * gap) / cols, cardH = 56;
        int sc = scroll[0];
        for (int i = 0; i < mods.size(); i++) {
            Mod m = mods.get(i);
            int x = cx + (i % cols) * (cardW + gap);
            int y = cy + (i / cols) * (cardH + gap) - sc;
            boolean on = m.get().getAsBoolean();
            boolean hov = in(mx, my, x, y, cardW, cardH) && my >= vy0 && my < vy1;
            Ui.rr(g, x, y, cardW, cardH, hov ? Ui.CARD_HI : Ui.CARD);
            Ui.border(g, x, y, cardW, cardH, on ? Ui.alpha(Ui.ACCENT, 210) : Ui.LINE);
            Ui.glyph(g, m.glyph(), x + cardW / 2 - 7, y + 7, 2, on ? Ui.ACCENT : Ui.DIM);
            Ui.ctext(g, m.name(), x + cardW / 2, y + 25, on ? Ui.TEXT : Ui.DIM);
            int bx = x + 6, by = y + cardH - 17, bw = cardW - 12;
            Ui.rr(g, bx, by, bw, 12, on ? Ui.GREEN : Ui.OFF);
            Ui.ctext(g, on ? "ENABLED" : "DISABLED", x + cardW / 2, by + 2, on ? Ui.BLACK : Ui.TEXT);
            visible(x, y, cardW, cardH, () -> {
                m.set().accept(!on);
                Config.save();
            });
            if (hov) hoverDesc = m.desc();
        }
        int rowsN = (mods.size() + cols - 1) / cols;
        return rowsN * (cardH + gap);
    }

    // ------------------------------------------------------------------ STATS

    private int drawStats(GuiGraphicsExtractor g, int cx, int cy, int cw) {
        int y = cy - scroll[1];

        // fortune card
        Ui.rr(g, cx, y, cw, 26, Ui.CARD);
        Ui.border(g, cx, y, cw, 26, Ui.LINE);
        g.fill(cx, y, cx + 2, y + 26, Ui.ACCENT);
        Ui.text(g, "FISHING FORTUNE", cx + 8, y + 4, Ui.DIM);
        Ui.text(g, Fortune.label(), cx + 8, y + 14, Ui.TEXT);
        String src = Fortune.tab >= 0 ? "from the tab list" : (Stats.lastFortune >= 0 ? "from your last catch" : "waiting for data");
        Ui.rtext(g, src, cx + cw - 8, y + 9, Ui.DIM);
        y += 32;

        int c1 = cx + cw - 232, c2 = cx + cw - 156, c3 = cx + cw - 86, c4 = cx + cw - 12;
        Ui.text(g, "WINDOW", cx + 8, y, Ui.DIM);
        Ui.rtext(g, "SEA ORBS", c1, y, Ui.DIM);
        Ui.rtext(g, "RAW COD", c2, y, Ui.DIM);
        Ui.rtext(g, "CATCHES", c3, y, Ui.DIM);
        Ui.rtext(g, "2X", c4, y, Ui.DIM);
        y += 12;

        String[] names = {"LAST 3 MINUTES", "LAST HOUR", "LAST 24 HOURS", "THIS SESSION"};
        long[][] rows = {Stats.sum(Stats.MIN3), Stats.sum(Stats.HOUR), Stats.sum(Stats.DAY), Stats.session()};
        double[] perHr = {20.0, 1.0, 1.0 / 24.0, 3_600_000.0 / Math.max(60_000.0, Stats.sessionMs())};
        for (int i = 0; i < rows.length; i++) {
            int ry = y + i * 27;
            Ui.rr(g, cx, ry, cw, 24, i % 2 == 0 ? Ui.CARD : Ui.CARD_ALT);
            g.fill(cx, ry, cx + 2, ry + 24, i == 0 ? Ui.ACCENT2 : Ui.LINE);
            long[] r = rows[i];
            Ui.text(g, names[i], cx + 8, ry + 3, Ui.TEXT);
            Ui.text(g, Stats.compact(r[1] * perHr[i]) + " cod / hr", cx + 8, ry + 13, Ui.DIM);
            Ui.rtext(g, Stats.fmt(r[0]), c1, ry + 8, Ui.ACCENT2);
            Ui.rtext(g, Stats.fmt(r[1]), c2, ry + 8, Ui.ACCENT);
            Ui.rtext(g, Stats.fmt(r[2]), c3, ry + 8, Ui.TEXT);
            Ui.rtext(g, Stats.fmt(r[3]), c4, ry + 8, Ui.WARN);
        }
        y += rows.length * 27 + 4;

        String label = confirmClear ? "CLICK AGAIN TO CLEAR" : "CLEAR ALL STATS";
        int bw = Ui.tw(label) + 20;
        Hit h = button(g, cx + cw - bw, y, bw, 16, label, confirmClear ? 0xFFB01B2E : Ui.CARD_HI, () -> {
            if (confirmClear) {
                Stats.clear();
                Earn.clear();
                confirmClear = false;
            } else {
                confirmClear = true;
            }
        });
        clearHit = h;
        Ui.text(g, "Counted from the chat lines. Kept for 24 hours.", cx + 2, y + 4, Ui.DIM);
        if (in(mx, my, cx + cw - bw, y, bw, 16)) hoverDesc = "Wipes the fishing stats AND the coins of every category.";
        y += 22;
        return y + scroll[1] - cy;
    }

    // ------------------------------------------------------------------ COINS

    private int drawCoins(GuiGraphicsExtractor g, int cx, int cy, int cw) {
        int y = cy - scroll[2];
        long[][] v = new long[4][3];
        long max = 1;
        for (int c = 0; c < 4; c++) {
            v[c][0] = Earn.coins(c, Earn.MIN3);
            v[c][1] = Earn.coins(c, Earn.MIN10);
            v[c][2] = Earn.coins(c, Earn.HOUR);
            max = Math.max(max, v[c][2]);
        }
        int[] cols = {Ui.ACCENT, 0xFFB08A5A, 0xFFE5243B, Ui.GREEN};
        int c1 = cx + cw - 190, c2 = cx + cw - 118, c3 = cx + cw - 10;
        Ui.rtext(g, "3 MIN", c1 + 50, y, Ui.DIM);
        Ui.rtext(g, "10 MIN", c2 + 50, y, Ui.DIM);
        Ui.rtext(g, "1 HOUR", c3, y, Ui.DIM);
        y += 11;
        for (int c = 0; c < 4; c++) {
            int ry = y + c * 40;
            boolean hov = in(mx, my, cx, ry, cw, 36) && my >= vy0 && my < vy1;
            Ui.rr(g, cx, ry, cw, 36, hov ? Ui.CARD_HI : Ui.CARD);
            Ui.border(g, cx, ry, cw, 36, Ui.LINE);
            g.fill(cx, ry, cx + 2, ry + 36, cols[c]);
            Ui.text(g, Earn.NAMES[c], cx + 8, ry + 5, Ui.TEXT);
            String sub = c == 0 ? "from Sea Orbs in chat"
                    : Earn.running(c) ? "timer " + Earn.clock(Earn.remaining(c))
                    : Earn.pending == c ? "SELL YOUR SACK NOW" : "sack timers";
            Ui.text(g, sub, cx + 8, ry + 17, Earn.pending == c ? Ui.RED : Ui.DIM);
            Ui.rtext(g, Stats.compact(v[c][0]), c1 + 50, ry + 5, Ui.TEXT);
            Ui.rtext(g, Stats.compact(v[c][1]), c2 + 50, ry + 5, Ui.TEXT);
            Ui.rtext(g, Stats.compact(v[c][2]), c3, ry + 5, Ui.WARN);
            int bx = cx + 8, bw = cw - 16, by = ry + 28;
            g.fill(bx, by, bx + bw, by + 3, Ui.OFF);
            g.fill(bx, by, bx + (int) (bw * (v[c][2] / (double) max)), by + 3, cols[c]);
            if (hov) hoverDesc = c == 0
                    ? "Sea Orbs x price of their rarity. Raw Cod is not counted as coins."
                    : "Coins from selling your " + Earn.NAMES[c].toLowerCase() + " sack. Start the timer in TIMERS.";
        }
        y += 4 * 40;
        return y + scroll[2] - cy;
    }

    // ------------------------------------------------------------------ TIMERS

    private int drawTimers(GuiGraphicsExtractor g, int cx, int cy, int cw) {
        int y = cy - scroll[3];
        for (int c = 1; c <= 3; c++) {
            final int cat = c;
            boolean run = Earn.running(c);
            boolean pend = Earn.pending == c;
            Ui.rr(g, cx, y, cw, 44, Ui.CARD);
            Ui.border(g, cx, y, cw, 44, pend ? Ui.RED : run ? Ui.alpha(Ui.GREEN, 220) : Ui.LINE);
            g.fill(cx, y, cx + 2, y + 44, pend ? Ui.RED : run ? Ui.GREEN : Ui.OFF);
            Ui.text(g, Earn.NAMES[c] + " SACK", cx + 8, y + 5, Ui.TEXT);
            String st = run ? Earn.clock(Earn.remaining(c)) : pend ? "READY - SELL NOW" : "idle";
            Ui.text(g, st, cx + 8, y + 17, pend ? Ui.RED : run ? Ui.GREEN : Ui.DIM);

            button(g, cx + cw - 58, y + 5, 52, 14, run ? "STOP" : "START", run ? 0xFFB01B2E : 0xFF1F8F52, () -> {
                if (Earn.running(cat)) Earn.stop(cat);
                else Earn.start(cat);
            });
            if (in(mx, my, cx + cw - 58, y + 5, 52, 14)) hoverDesc = "Starts a countdown. At 0 it rings and shows a title; then sell your sack.";

            // length row with - / +
            int plusX = cx + cw - 20, valX = plusX - 56, minusX = valX - 18;
            Ui.text(g, "Length", cx + 8, y + 29, Ui.DIM);
            button(g, minusX, y + 25, 14, 14, "-", Ui.CARD_HI, () -> bump(Config.I.timerMin, cat, -1, 1, 120));
            Ui.ctext(g, Config.I.timerMin[c] + " min", valX + 28, y + 29, Ui.WARN);
            button(g, plusX, y + 25, 14, 14, "+", Ui.CARD_HI, () -> bump(Config.I.timerMin, cat, 1, 1, 120));
            if (in(mx, my, cx, y + 22, cw - 70, 20)) hoverDesc = "How long the countdown runs. Shift + click = 10 minutes.";
            y += 48;
        }
        Ui.text(g, "Sell lines are matched by sellRegex in config.json.", cx + 2, y + 2, Ui.DIM);
        y += 16;
        return y + scroll[3] - cy;
    }

    private void bump(int[] arr, int idx, int dir, int min, int max) {
        int step = shift() ? 10 : 1;
        arr[idx] = Math.max(min, Math.min(max, arr[idx] + dir * step));
        Config.save();
    }

    // ------------------------------------------------------------------ SETTINGS

    private int drawSettings(GuiGraphicsExtractor g, int cx, int cy, int cw) {
        int y = cy - scroll[4];
        int i = 0;
        for (Num n : nums) {
            Ui.rr(g, cx, y, cw, 18, i++ % 2 == 0 ? Ui.CARD : Ui.CARD_ALT);
            Ui.text(g, n.label(), cx + 6, y + 5, Ui.TEXT);
            int plusX = cx + cw - 20, valX = plusX - 56, minusX = valX - 18;
            button(g, minusX, y + 2, 14, 14, "-", Ui.CARD_HI, () -> step(n, -1));
            Ui.ctext(g, n.get().getAsInt() + (n.unit().isEmpty() ? "" : " " + n.unit()), valX + 28, y + 5, Ui.WARN);
            button(g, plusX, y + 2, 14, 14, "+", Ui.CARD_HI, () -> step(n, 1));
            if (in(mx, my, cx, y, cw, 18) && my >= vy0 && my < vy1) hoverDesc = n.desc();
            y += 20;
        }
        Ui.text(g, "Tip: all delays at 0 = the fastest the game allows.", cx + 2, y + 3, Ui.DIM);
        y += 16;
        return y + scroll[4] - cy;
    }

    private void step(Num n, int dir) {
        int st = n.step() * (shift() ? 10 : 1);
        n.set().accept(Math.max(n.min(), Math.min(n.max(), n.get().getAsInt() + dir * st)));
        Config.save();
    }

    private boolean shift() {
        long win = GLFW.glfwGetCurrentContext();
        return win != 0L && (GLFW.glfwGetKey(win, GLFW.GLFW_KEY_LEFT_SHIFT) == GLFW.GLFW_PRESS
                || GLFW.glfwGetKey(win, GLFW.GLFW_KEY_RIGHT_SHIFT) == GLFW.GLFW_PRESS);
    }

    // ------------------------------------------------------------------ helpers

    private Hit button(GuiGraphicsExtractor g, int x, int y, int w, int h, String label, int color, Runnable r) {
        boolean hov = in(mx, my, x, y, w, h) && my >= vy0 && my < vy1;
        Ui.pill(g, x, y, w, h, label, color, hov);
        return visible(x, y, w, h, r);
    }

    private Hit visible(int x, int y, int w, int h, Runnable r) {
        if (y + h <= vy0 || y >= vy1) return null;
        Hit hit = new Hit(x, y, w, h, r);
        hits.add(hit);
        return hit;
    }

    private static boolean in(double a, double b, int x, int y, int w, int h) {
        return a >= x && a < x + w && b >= y && b < y + h;
    }

    // ------------------------------------------------------------------ mouse (polled from GLFW)

    private void handleMouse() {
        long win = GLFW.glfwGetCurrentContext();
        if (win == 0L) return;
        boolean down = GLFW.glfwGetMouseButton(win, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        if (down && !wasDown) { // fresh press
            boolean onClear = false;
            for (int i = hits.size() - 1; i >= 0; i--) {
                Hit h = hits.get(i);
                if (!h.in(mx, my)) continue;
                onClear = h == clearHit;
                h.r().run();
                break;
            }
            if (!onClear && confirmClear) confirmClear = false;
        }
        wasDown = down;
    }
}
