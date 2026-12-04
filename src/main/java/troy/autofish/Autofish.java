package troy.autofish;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** XPlus Autofish - client-side auto fisher with catch statistics. */
public final class Autofish implements ClientModInitializer {
    public static final String ID = "autofish";
    public static final Logger LOG = LoggerFactory.getLogger("XPlus Autofish");

    public static KeyMapping K_MENU, K_TOGGLE;

    @Override
    public void onInitializeClient() {
        Config.load();
        Stats.load();

        KeyMapping.Category cat = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(ID, "main"));
        K_MENU = reg("menu", GLFW.GLFW_KEY_RIGHT_CONTROL, cat);
        K_TOGGLE = reg("toggle", GLFW.GLFW_KEY_UNKNOWN, cat);

        ClientTickEvents.END_CLIENT_TICK.register(Autofish::onTick);

        // Sea Orb / Double Catch lines arrive as system messages on most servers, as chat on others
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay) feed(message);
        });
        ClientReceiveMessageEvents.CHAT.register((message, signed, sender, params, ts) -> feed(message));

        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(ID, "overlay"), (graphics, tickCounter) -> {
            Hud.draw(graphics);
            // once per rendered frame: reels the moment a bite shows up, without waiting for the next tick
            Engine.onFrame(Minecraft.getInstance());
        });

        Earn.load();
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            Stats.save();
            Earn.save();
        }));
        LOG.info("XPlus Autofish armed.");
    }

    private static void feed(net.minecraft.network.chat.Component message) {
        Stats.onMessage(message);
        Earn.onMessage(message.getString());
    }

    private static void onTick(Minecraft mc) {
        while (K_MENU.consumeClick()) {
            if (Scr.get(mc) == null) Scr.set(mc, new FishScreen());
        }
        while (K_TOGGLE.consumeClick()) {
            Config.I.enabled = !Config.I.enabled;
            Config.save();
            Msg.overlay(mc, Msg.S + "b[Autofish] " + (Config.I.enabled ? Msg.S + "aON" : Msg.S + "cOFF"));
        }
        Fortune.tick(mc);
        Stats.tick();
        Earn.tick(mc);
        Engine.onTick(mc);
    }

    private static KeyMapping reg(String name, int key, KeyMapping.Category cat) {
        return KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key." + ID + "." + name, InputConstants.Type.KEYSYM, key, cat));
    }
}
