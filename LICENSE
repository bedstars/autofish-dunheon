package troy.autofish;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Counts Sea Orbs and Raw Cod from chat.
 *
 *   SEA ORB FOUND! Sea Orb x127!                      -> 127 orbs, 127 cod, fortune 12700
 *   DOUBLE CATCH! Your rod doubled your Raw Cod.      (comes first)
 *   SEA ORB FOUND! Sea Orb x254!                      -> 254 orbs, 254 cod, a 2x catch
 *
 * The number in the Sea Orb line is already the final amount, so it is taken as is.
 * Every catch is stored with a timestamp so the 3 minute / 1 hour / 24 hour windows are exact.
 */
public final class Stats {
    private Stats() {}

    private static final Gson GSON = new GsonBuilder().create();
    private static final Pattern ORB = Pattern.compile("SEA ORB FOUND!\\s*Sea Orb x([0-9][0-9,._]*)");
    private static final Pattern DOUBLE = Pattern.compile("DOUBLE CATCH!.*Raw Cod");

    public static final long MIN3 = 3 * 60_000L, MIN10 = 10 * 60_000L, HOUR = 60 * 60_000L, DAY = 24 * HOUR;

    /** One catch. */
    public static final class Ev {
        public long t;
        public long orbs, cod;
        public boolean dbl;
        public long coins;
        public int rar = -1;
    }

    private static class Save {
        List<Ev> events = new ArrayList<>();
    }

    private static List<Ev> events = new ArrayList<>();
    private static long doubleSeen = 0;
    private static long sessionStart = System.currentTimeMillis();
    private static long lastSave = 0;
    private static boolean dirty = false;

    /** Estimated fishing fortune from the last catch (orbs / 2 if doubled, x100). -1 = none yet. */
    public static long lastFortune = -1;

    public static void load() {
        try {
            Path p = Config.dir().resolve("stats.json");
            if (Files.exists(p)) {
                Save s = GSON.fromJson(Files.readString(p), Save.class);
                if (s != null && s.events != null) events = new ArrayList<>(s.events);
            }
        } catch (Throwable t) {
            Autofish.LOG.warn("Could not read stats, starting empty", t);
            events = new ArrayList<>();
        }
        prune();
    }

    public static synchronized void save() {
        try {
            Save s = new Save();
            s.events = new ArrayList<>(events);
            Files.writeString(Config.dir().resolve("stats.json"), GSON.toJson(s));
            dirty = false;
            lastSave = System.currentTimeMillis();
        } catch (Throwable t) {
            Autofish.LOG.warn("Could not save stats", t);
        }
    }

    /** Called every tick: writes the file at most every 20 s, and only if something changed. */
    public static void tick() {
        if (dirty && System.currentTimeMillis() - lastSave > 20_000L) {
            prune();
            save();
        }
    }

    private static void prune() {
        long cut = System.currentTimeMillis() - DAY;
        events.removeIf(e -> e.t < cut);
    }

    // rarity colours: uncommon green, rare blue, epic purple, legendary gold, mythic pink, divine aqua
    private static final int[] RAR_RGB = {0x55FF55, 0x5555FF, 0xAA00AA, 0xFFAA00, 0xFF55FF, 0x55FFFF};
    public static final String[] RAR = {"UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC", "DIVINE"};
    private static boolean warnedRar = false;

    /** Rarity from the colour of the "Sea Orb" part of the chat line, -1 if it has none. */
    private static int rarityOf(Component c) {
        int[] found = {-1};
        try {
            c.visit((style, text) -> {
                if (found[0] < 0 && text.contains("Sea Orb") && style.getColor() != null) found[0] = style.getColor().getValue();
                return Optional.empty();
            }, Style.EMPTY);
        } catch (Throwable ignored) {
        }
        if (found[0] < 0) return -1;
        int best = 0;
        long bd = Long.MAX_VALUE;
        for (int i = 0; i < RAR_RGB.length; i++) {
            long dr = ((found[0] >> 16) & 255) - ((RAR_RGB[i] >> 16) & 255);
            long dg = ((found[0] >> 8) & 255) - ((RAR_RGB[i] >> 8) & 255);
            long db = (found[0] & 255) - (RAR_RGB[i] & 255);
            long d = dr * dr + dg * dg + db * db;
            if (d < bd) {
                bd = d;
                best = i;
            }
        }
        return best;
    }

    /** Feed every chat / system line in here. */
    public static synchronized void onMessage(Component msg) {
        if (msg == null) return;
        String raw = msg.getString();
        String s = raw.replaceAll("\u00a7.", "").trim();
        long now = System.currentTimeMillis();
        if (DOUBLE.matcher(s).find()) {
            doubleSeen = now;
            return;
        }
        Matcher m = ORB.matcher(s);
        if (!m.find()) return;
        long n;
        try {
            n = Long.parseLong(m.group(1).replaceAll("[^0-9]", ""));
        } catch (NumberFormatException e) {
            return;
        }
        boolean dbl = now - doubleSeen < 3000L;
        doubleSeen = 0;
        Ev e = new Ev();
        e.t = now;
        e.orbs = n;
        e.cod = n;        // cod drops follow the same fortune roll as the orb
        e.dbl = dbl;
        e.rar = Config.I.forceRarity >= 0 && Config.I.forceRarity < 6 ? Config.I.forceRarity : rarityOf(msg);
        if (e.rar >= 0) e.coins = n * Config.I.orbPrice[e.rar];
        else if (!warnedRar) {
            warnedRar = true;
            Autofish.LOG.warn("Sea Orb line had no colour, so no coins were counted for it");
        }
        events.add(e);
        lastFortune = (dbl ? n / 2 : n) * 100L;
        dirty = true;
    }

    /** Totals over the last {@code windowMs}; pass Long.MAX_VALUE for everything stored. */
    public static synchronized long[] sum(long windowMs) {
        long cut = windowMs == Long.MAX_VALUE ? 0 : System.currentTimeMillis() - windowMs;
        long orbs = 0, cod = 0, catches = 0, dbls = 0, coins = 0;
        for (Ev e : events) {
            if (e.t < cut) continue;
            orbs += e.orbs;
            cod += e.cod;
            catches++;
            coins += e.coins;
            if (e.dbl) dbls++;
        }
        return new long[]{orbs, cod, catches, dbls, coins};
    }

    /** Totals since the game was started. */
    public static synchronized long[] session() {
        long orbs = 0, cod = 0, catches = 0, dbls = 0, coins = 0;
        for (Ev e : events) {
            if (e.t < sessionStart) continue;
            orbs += e.orbs;
            cod += e.cod;
            catches++;
            coins += e.coins;
            if (e.dbl) dbls++;
        }
        return new long[]{orbs, cod, catches, dbls, coins};
    }

    public static long coins(long windowMs) {
        return sum(windowMs)[4];
    }

    public static long sessionMs() {
        return System.currentTimeMillis() - sessionStart;
    }

    public static synchronized void clear() {
        events.clear();
        sessionStart = System.currentTimeMillis();
        lastFortune = -1;
        save();
    }

    public static String fmt(long v) {
        return String.format(java.util.Locale.ROOT, "%,d", v);
    }

    public static String compact(double v) {
        if (v >= 1_000_000_000) return String.format(java.util.Locale.ROOT, "%.2fB", v / 1e9);
        if (v >= 1_000_000) return String.format(java.util.Locale.ROOT, "%.2fM", v / 1e6);
        if (v >= 10_000) return String.format(java.util.Locale.ROOT, "%.1fK", v / 1e3);
        return fmt(Math.round(v));
    }
}
