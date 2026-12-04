package troy.autofish;

import net.minecraft.client.Minecraft;

import java.lang.reflect.Method;
import java.util.Collection;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the "Fortune: 12704.0625" line from the tab list (the STATISTICS column).
 * Only a line that STARTS with "Fortune:" counts, so "Garden Fortune", "Lootbox Luck" and
 * "Magic Find" are ignored. Reflection keeps it working if a tab-list method is renamed.
 */
public final class Fortune {
    private Fortune() {}

    private static final Pattern P = Pattern.compile("^\\W*Fortune\\s*:\\D*([0-9][0-9,]*(?:\\.[0-9]+)?)", Pattern.CASE_INSENSITIVE);

    /** Latest fortune read from the tab list, -1 if none was found. */
    public static double tab = -1;
    private static long next = 0;

    public static void tick(Minecraft mc) {
        long now = System.currentTimeMillis();
        if (now < next) return;
        next = now + 1000L;
        if (mc.player == null || mc.level == null) return;
        try {
            Object conn = Msg.field(mc.player, "connection");
            if (conn == null) return;
            Method m = find(conn.getClass(), "getOnlinePlayers", 0);
            if (m == null) return;
            Object col = m.invoke(conn);
            if (!(col instanceof Collection<?> c)) return;
            for (Object info : c) {
                Method dn = find(info.getClass(), "getTabListDisplayName", 0);
                if (dn == null) continue;
                Object comp = dn.invoke(info);
                if (comp == null) continue;
                Method gs = find(comp.getClass(), "getString", 0);
                if (gs == null) continue;
                String line = String.valueOf(gs.invoke(comp));
                Matcher mt = P.matcher(line.trim());
                if (mt.find()) {
                    tab = Double.parseDouble(mt.group(1).replace(",", ""));
                    return;
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /** Best known fishing fortune: the tab value, else the estimate from the last Sea Orb catch. */
    public static double best() {
        if (tab >= 0) return tab;
        return Stats.lastFortune;
    }

    public static String label() {
        double f = best();
        if (f < 0) return "--";
        return String.format(java.util.Locale.ROOT, "%,d", Math.round(f));
    }

    private static Method find(Class<?> c, String name, int args) {
        for (Method m : c.getMethods()) {
            if (m.getName().equals(name) && m.getParameterCount() == args) {
                m.setAccessible(true);
                return m;
            }
        }
        return null;
    }
}
