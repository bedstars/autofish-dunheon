package troy.autofish;

import com.google.gson.Gson;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Coins per category: FISHING / MINING / DUNGEONS / FARMING.
 *
 *   FISHING  : every Sea Orb line in chat is worth (amount x price of its rarity) - see {@link Stats}.
 *   others   : sack timers. Start one in the menu, it rings and shows a title when it hits 0, you sell the
 *              sack, and the coins from the sell chat line are added to that category.
 */
public final class Earn {
    private Earn() {}

    public static final String[] NAMES = {"FISHING", "MINING", "DUNGEONS", "FARMING"};
    public static final long MIN3 = Stats.MIN3, MIN10 = Stats.MIN10, HOUR = Stats.HOUR, DAY = Stats.DAY;
    private static final long SELL_WINDOW = 120_000L; // a sell keeps counting for 2 minutes after the last sell line

    public static final class Ev {
        public long t;
        public int cat;
        public long coins;
    }

    private static class Save {
        List<Ev> events = new ArrayList<>();
    }

    private static final Gson GSON = new Gson();
    private static List<Ev> events = new ArrayList<>();
    private static boolean dirty = false;
    private static long lastSave = 0;

    /** Timer end per category (0 = not running). */
    private static final long[] end = new long[4];
    /** Category waiting for its sack to be sold, -1 = none. */
    public static int pending = -1;
    private static long lastSell = 0;
    private static int rings = 0;
    private static long nextRing = 0;

    private static Pattern sell;
    private static String sellSrc = "";

    // ------------------------------------------------------------------ storage

    public static void load() {
        try {
            Path p = Config.dir().resolve("earn.json");
            if (Files.exists(p)) {
                Save s = GSON.fromJson(Files.readString(p), Save.class);
                if (s != null && s.events != null) events = new ArrayList<>(s.events);
            }
        } catch (Throwable t) {
            Autofish.LOG.warn("Could not read earnings, starting empty", t);
            events = new ArrayList<>();
        }
        long cut = System.currentTimeMillis() - DAY;
        events.removeIf(e -> e.t < cut);
    }

    public static synchronized void save() {
        try {
            Save s = new Save();
            s.events = new ArrayList<>(events);
            Files.writeString(Config.dir().resolve("earn.json"), GSON.toJson(s));
            dirty = false;
            lastSave = System.currentTimeMillis();
        } catch (Throwable t) {
            Autofish.LOG.warn("Could not save earnings", t);
        }
    }

    // ------------------------------------------------------------------ numbers

    /** Coins earned in a category over the last {@code windowMs}. */
    public static synchronized long coins(int cat, long windowMs) {
        if (cat == 0) return Stats.coins(windowMs);
        long cut = System.currentTimeMillis() - windowMs;
        long sum = 0;
        for (Ev e : events) if (e.cat == cat && e.t >= cut) sum += e.coins;
        return sum;
    }

    public static synchronized void clear() {
        events.clear();
        pending = -1;
        save();
    }

    // ------------------------------------------------------------------ timers

    public static void start(int cat) {
        if (cat < 1 || cat > 3) return;
        end[cat] = System.currentTimeMillis() + Config.I.timerMin[cat] * 60_000L;
        if (pending == cat) pending = -1;
    }

    public static void stop(int cat) {
        if (cat < 1 || cat > 3) return;
        end[cat] = 0;
        if (pending == cat) pending = -1;
    }

    public static boolean running(int cat) {
        return cat >= 1 && cat <= 3 && end[cat] != 0;
    }

    public static long remaining(int cat) {
        return running(cat) ? Math.max(0, end[cat] - System.currentTimeMillis()) : 0;
    }

    public static String clock(long ms) {
        long s = (ms + 999) / 1000;
        return String.format(java.util.Locale.ROOT, "%d:%02d", s / 60, s % 60);
    }

    public static void tick(Minecraft mc) {
        long now = System.currentTimeMillis();
        for (int c = 1; c <= 3; c++) {
            if (end[c] != 0 && now >= end[c]) {
                end[c] = 0;
                pending = c;
                lastSell = 0;
                alert(mc, c);
            }
        }
        if (rings > 0 && now >= nextRing && mc.player != null) {
            rings--;
            nextRing = now + 350;
            Msg.call(mc.player, "playSound", SoundEvents.PLAYER_LEVELUP, 1.0f, 1.0f);
        }
        if (pending >= 0 && lastSell != 0 && now - lastSell > SELL_WINDOW) pending = -1;
        if (dirty && now - lastSave > 20_000L) save();
    }

    private static void alert(Minecraft mc, int cat) {
        rings = 4;
        nextRing = 0;
        Component title = Component.literal(Msg.S + "c" + Msg.S + "l" + NAMES[cat] + " SACK READY");
        Component sub = Component.literal(Msg.S + "eTime to sell your sack");
        Object gui = Msg.field(mc, "gui");
        boolean shown = false;
        if (gui != null) {
            Msg.call(gui, "setTimes", 5, 80, 15);
            Msg.call(gui, "setSubtitle", sub);
            shown = Msg.call(gui, "setTitle", title);
        }
        if (!shown) Msg.overlay(mc, Msg.S + "c" + NAMES[cat] + " SACK READY - sell it now");
        Msg.chat(mc, Msg.S + "b[Autofish] " + Msg.S + "e" + NAMES[cat] + " timer finished - sell your sack");
    }

    // ------------------------------------------------------------------ sell lines

    /** Feed every chat line in here: counts the coins of a sack sell for the category that is waiting. */
    public static synchronized void onMessage(String raw) {
        if (raw == null || pending < 0) return;
        if (!Config.I.sellRegex.equals(sellSrc)) {
            sellSrc = Config.I.sellRegex;
            try {
                sell = Pattern.compile(sellSrc);
            } catch (Throwable t) {
                sell = null;
                Autofish.LOG.warn("Bad sell pattern in config.json", t);
            }
        }
        if (sell == null) return;
        String s = raw.replaceAll("\u00a7.", "").trim();
        Matcher m = sell.matcher(s);
        if (!m.find()) return;
        long coins;
        try {
            coins = Long.parseLong(m.group(1).replaceAll("[^0-9]", ""));
        } catch (Throwable t) {
            return;
        }
        if (coins <= 0) return;
        Ev e = new Ev();
        e.t = System.currentTimeMillis();
        e.cat = pending;
        e.coins = coins;
        events.add(e);
        lastSell = e.t;
        dirty = true;
    }
}
