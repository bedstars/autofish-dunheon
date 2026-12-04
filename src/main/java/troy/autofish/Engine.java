package troy.autofish;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Field;

/**
 * The fishing brain. Runs every client tick AND every rendered frame, so delays set to 0 really are
 * as fast as the game can react.
 *
 *   BITE    : hook "biting" flag (synced by the server) OR a sharp downward dip of the bobber.
 *   REEL    : right-click after the reel delay. If the hook is still out afterwards the reel is retried
 *             (reelRetries), and a bite that is not answered within a short time is reeled anyway,
 *             so a fish is never left hanging.
 *   RECAST  : cast again after the recast delay.
 *   PERSIST : rod in hand, no hook out -> cast after persistentSecs if water is around (default 3 s),
 *             otherwise after noWaterSecs (10 s).
 */
public final class Engine {
    private Engine() {}

    private static final long VERIFY_MS = 700;   // how long after a reel the hook must be gone
    private static final long STUCK_MS = 900;    // a bite older than this is reeled even if detection hiccuped

    private static Field bitingField;
    private static boolean looked;

    private static long biteAt = 0;       // when the current bite was first seen (0 = none)
    private static long reelAt = 0;       // scheduled reel time (0 = none)
    private static long reeledAt = 0;     // last reel sent
    private static int retries = 0;
    private static long castAt = 0;       // scheduled recast time (0 = none)
    private static long idleSince = 0;    // when we started to have no hook out
    private static long waterCheckAt = 0;
    private static boolean waterNear = false;
    private static boolean warnedRod = false;

    public static long casts = 0, reels = 0;

    public static void reset() {
        biteAt = reelAt = reeledAt = castAt = idleSince = 0;
        retries = 0;
    }

    // ------------------------------------------------------------------ entry points

    public static void onTick(Minecraft mc) {
        run(mc);
    }

    public static void onFrame(Minecraft mc) {
        run(mc);
    }

    private static void run(Minecraft mc) {
        if (!Config.I.enabled || mc.player == null || mc.level == null || Scr.get(mc) != null) {
            reset();
            return;
        }
        InteractionHand hand = rodHand(mc);
        if (hand == null) {
            reset();
            return;
        }
        if (Config.I.breakProtection && nearlyBroken(mc, hand)) {
            if (!warnedRod) {
                warnedRod = true;
                Msg.overlay(mc, Msg.S + "c[Autofish] Rod is about to break - paused");
            }
            reset();
            return;
        }
        warnedRod = false;

        long now = System.currentTimeMillis();
        FishingHook hook = mc.player.fishing;

        if (hook == null) {
            // ---- no hook out: recast / persistent
            biteAt = reelAt = 0;
            if (idleSince == 0) idleSince = now;
            if (reeledAt != 0 && castAt == 0) {
                // just finished a reel: cast again after the recast delay
                castAt = now + Config.I.recastDelayMs;
                reeledAt = 0;
                retries = 0;
            }
            if (castAt != 0 && now >= castAt) {
                cast(mc, hand);
                return;
            }
            if (Config.I.persistent && castAt == 0) {
                long wait = (waterAround(mc, now) ? Config.I.persistentSecs : Config.I.noWaterSecs) * 1000L;
                if (now - idleSince >= wait) cast(mc, hand);
            }
            return;
        }

        // ---- hook out
        idleSince = 0;
        castAt = 0;

        if (reeledAt != 0) {
            // we already reeled: hook should vanish; if it does not, try again
            if (now - reeledAt >= VERIFY_MS) {
                if (retries < Config.I.reelRetries) {
                    retries++;
                    reel(mc, hand, now);
                } else {
                    reeledAt = 0;
                    retries = 0;
                }
            }
            return;
        }

        boolean bite = isBite(hook);
        if (bite && biteAt == 0) {
            biteAt = now;
            reelAt = now + Config.I.reelDelayMs;
        }
        if (biteAt != 0 && !bite && now - biteAt > STUCK_MS) {
            biteAt = reelAt = 0; // false alarm that faded out
        }
        if (reelAt != 0 && now >= reelAt) {
            reel(mc, hand, now);
        } else if (biteAt != 0 && now - biteAt >= STUCK_MS + Config.I.reelDelayMs) {
            reel(mc, hand, now); // watchdog: never leave a bite unanswered
        }
    }

    // ------------------------------------------------------------------ actions

    private static void reel(Minecraft mc, InteractionHand hand, long now) {
        use(mc, hand);
        reeledAt = now;
        biteAt = reelAt = 0;
        reels++;
    }

    private static void cast(Minecraft mc, InteractionHand hand) {
        use(mc, hand);
        castAt = 0;
        idleSince = System.currentTimeMillis(); // give the hook time to show up before trying again
        casts++;
    }

    private static void use(Minecraft mc, InteractionHand hand) {
        if (mc.gameMode == null || mc.player == null) return;
        mc.gameMode.useItem(mc.player, hand);
        if (Config.I.armSwing) mc.player.swing(hand);
    }

    // ------------------------------------------------------------------ detection

    private static boolean isBite(FishingHook hook) {
        if (!looked) {
            looked = true;
            for (Class<?> c = FishingHook.class; c != null && bitingField == null; c = c.getSuperclass()) {
                try {
                    bitingField = c.getDeclaredField("biting");
                    bitingField.setAccessible(true);
                } catch (Throwable ignored) {
                }
            }
        }
        try {
            if (bitingField != null && bitingField.getBoolean(hook)) return true;
        } catch (Throwable ignored) {
        }
        // fallback: the bobber is yanked down when a fish bites
        Vec3 v = hook.getDeltaMovement();
        return hook.isInWater() && v.y < -0.12;
    }

    // ------------------------------------------------------------------ helpers

    private static InteractionHand rodHand(Minecraft mc) {
        if (mc.player.getMainHandItem().is(Items.FISHING_ROD)) return InteractionHand.MAIN_HAND;
        if (mc.player.getOffhandItem().is(Items.FISHING_ROD)) return InteractionHand.OFF_HAND;
        return null;
    }

    private static boolean nearlyBroken(Minecraft mc, InteractionHand hand) {
        ItemStack s = hand == InteractionHand.MAIN_HAND ? mc.player.getMainHandItem() : mc.player.getOffhandItem();
        return s.isDamageableItem() && s.getMaxDamage() - s.getDamageValue() <= 2;
    }

    /** Is there water within waterRadius blocks? Cached for half a second. */
    private static boolean waterAround(Minecraft mc, long now) {
        if (now < waterCheckAt) return waterNear;
        waterCheckAt = now + 500;
        int r = Math.max(2, Config.I.waterRadius);
        BlockPos p = mc.player.blockPosition();
        waterNear = false;
        outer:
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                for (int dy = -3; dy <= 1; dy++) {
                    var f = mc.level.getFluidState(p.offset(dx, dy, dz));
                    if (f.getType() == Fluids.WATER || f.getType() == Fluids.FLOWING_WATER) {
                        waterNear = true;
                        break outer;
                    }
                }
            }
        }
        return waterNear;
    }

    public static String status(Minecraft mc) {
        if (!Config.I.enabled) return "OFF";
        if (mc.player == null) return "IDLE";
        if (rodHand(mc) == null) return "NO ROD";
        return mc.player.fishing == null ? "CASTING" : (biteAt != 0 || reeledAt != 0 ? "REELING" : "FISHING");
    }
}
