package troy.autofish;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;

/** Persistent settings (config/xplus-autofish/config.json). */
public final class Config {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    public static Config I = new Config();

    // ---- modules ----
    public boolean enabled = true;
    public boolean persistent = true;
    public boolean breakProtection = true;
    public boolean armSwing = true;
    public boolean hudFortune = true;
    public boolean hudStats = true;
    public boolean hudCoins = true;
    // for now every Sea Orb counts as this rarity (index into orbPrice: 0 uncommon .. 3 legendary .. 5 divine). -1 = detect from chat colour
    public int forceRarity = 3;

    // ---- coins ----
    // Sea Orb price per rarity: uncommon, rare, epic, legendary, mythic, divine (each tier = 16 of the one below)
    public long[] orbPrice = {20L, 320L, 5120L, 81920L, 1310720L, 20971520L};
    // chat line printed when you sell a sack; group 1 must be the coins. Change it in config.json if your server words it differently.
    public String sellRegex = "You sold .*? from your sack for ([0-9][0-9,]*) Coins";
    // sack timer length in minutes: fishing (unused), mining, dungeons, farming
    public int[] timerMin = {0, 30, 30, 30};

    // ---- timings (all as low as the game allows by default) ----
    public int reelDelayMs = 0;       // wait after a bite before reeling in
    public int recastDelayMs = 50;    // wait after reeling before casting again
    public int persistentSecs = 3;    // recast wait when water is around and a rod is in hand (1..10)
    public int noWaterSecs = 10;      // recast wait when no water was found nearby
    public int reelRetries = 3;       // extra reel attempts if the hook is still out after reeling
    public int waterRadius = 6;       // blocks searched for water around you

    public static Path dir() {
        try {
            Path d = FabricLoader.getInstance().getConfigDir().resolve("xplus-autofish");
            Files.createDirectories(d);
            return d;
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    public static void load() {
        try {
            Path p = dir().resolve("config.json");
            if (Files.exists(p)) {
                Config c = GSON.fromJson(Files.readString(p), Config.class);
                if (c != null) I = c;
            }
        } catch (Throwable t) {
            Autofish.LOG.warn("Could not read config, using defaults", t);
            I = new Config();
        }
        I.persistentSecs = Math.max(1, Math.min(10, I.persistentSecs));
        long[] def = {20L, 320L, 5120L, 81920L, 1310720L, 20971520L};
        if (I.orbPrice == null || I.orbPrice.length != 6) I.orbPrice = def;
        int[] tm = {0, 30, 30, 30};
        if (I.timerMin == null || I.timerMin.length != 4) I.timerMin = tm;
        if (I.sellRegex == null || I.sellRegex.isEmpty() || I.sellRegex.equals("(?i)sold.*?([0-9][0-9,]*)\\s*coins")) I.sellRegex = "You sold .*? from your sack for ([0-9][0-9,]*) Coins";
    }

    public static void save() {
        try {
            Files.writeString(dir().resolve("config.json"), GSON.toJson(I));
        } catch (Throwable t) {
            Autofish.LOG.warn("Could not save config", t);
        }
    }
}
