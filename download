package troy.autofish;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** In-game overlay: fishing fortune pill and the small "last 3 minutes" stats box. */
final class Hud {
    private Hud() {}

    static void draw(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        if (Scr.get(mc) instanceof FishScreen) return;

        int y = 4;
        if (Config.I.hudFortune) {
            String t = "FISHING FORTUNE  " + Fortune.label();
            Ui.rr(g, 4, y, Ui.tw(t) + 16, 14, 0xC00A1216);
            g.fill(4, y, 6, y + 14, Ui.ACCENT);
            Ui.text(g, t, 11, y + 3, Ui.TEXT);
            y += 18;
        }
        if (Config.I.hudStats) {
            long[] a = Stats.sum(Stats.MIN3);
            long[] b = Stats.sum(Stats.HOUR);
            String[] lines = {
                    "3 MIN   " + Stats.fmt(a[0]) + " orbs   " + Stats.fmt(a[1]) + " cod",
                    "1 HOUR  " + Stats.fmt(b[0]) + " orbs   " + Stats.fmt(b[1]) + " cod"};
            int w = 0;
            for (String s : lines) w = Math.max(w, Ui.tw(s));
            Ui.rr(g, 4, y, w + 16, 8 + lines.length * 11, 0xC00A1216);
            g.fill(4, y, 6, y + 8 + lines.length * 11, Ui.ACCENT2);
            for (int i = 0; i < lines.length; i++) Ui.text(g, lines[i], 11, y + 5 + i * 11, Ui.TEXT);
            y += 14 + lines.length * 11;
        }
        if (Config.I.hudCoins) {
            int rows = Earn.NAMES.length;
            String[] lines = new String[rows];
            int w = 0;
            for (int c = 0; c < rows; c++) {
                String tail = Earn.running(c) ? "   " + Earn.clock(Earn.remaining(c)) : (Earn.pending == c ? "   SELL!" : "");
                lines[c] = Earn.NAMES[c].substring(0, 4) + "  " + Stats.compact(Earn.coins(c, Earn.MIN3)) + " / "
                        + Stats.compact(Earn.coins(c, Earn.MIN10)) + " / " + Stats.compact(Earn.coins(c, Earn.HOUR)) + tail;
                w = Math.max(w, Ui.tw(lines[c]));
            }
            Ui.rr(g, 4, y, w + 16, 8 + rows * 11, 0xC00A1216);
            g.fill(4, y, 6, y + 8 + rows * 11, Ui.WARN);
            for (int c = 0; c < rows; c++) {
                int col = Earn.pending == c ? Ui.RED : Ui.TEXT;
                Ui.text(g, lines[c], 11, y + 5 + c * 11, col);
            }
            y += 14 + rows * 11;
        }
        if (Config.I.enabled) {
            String t = "AUTOFISH  " + Engine.status(mc);
            Ui.rr(g, 4, y, Ui.tw(t) + 16, 14, 0xC00A1216);
            g.fill(4, y, 6, y + 14, Ui.GREEN);
            Ui.text(g, t, 11, y + 3, Ui.DIM);
        }
    }
}
