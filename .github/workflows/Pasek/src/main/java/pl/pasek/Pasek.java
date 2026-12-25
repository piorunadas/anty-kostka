package pl.pasek;

import com.google.gson.Gson;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Files;
import java.nio.file.Path;

public class Pasek implements ClientModInitializer {
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("pasek.json");
    /** 9 wpisów "id|nazwa", pusty napis = slot bez zapisu. */
    private String[] saved;
    private int next = -1;
    private int wait;

    @Override
    public void onInitializeClient() {
        try {
            if (Files.exists(FILE)) saved = new Gson().fromJson(Files.readString(FILE), String[].class);
        } catch (Exception ignored) {
            // uszkodzony plik = brak zapisu
        }
        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath("pasek", "main"));
        KeyMapping save = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.pasek.save", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, category));
        KeyMapping load = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.pasek.load", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, category));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (save.consumeClick()) save(mc);
            while (load.consumeClick()) {
                if (saved == null || saved.length != 9) message(mc, "Najpierw zapisz pasek");
                else next = 0;
            }
            step(mc);
        });
    }

    private static String id(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    private static String key(ItemStack stack) {
        return stack.isEmpty() ? "" : id(stack) + "|" + stack.getHoverName().getString();
    }

    private static void message(Minecraft mc, String text) {
        if (mc.player != null) mc.player.displayClientMessage(Component.literal(text), true);
    }

    private void save(Minecraft mc) {
        if (mc.player == null) return;
        saved = new String[9];
        for (int i = 0; i < 9; i++) saved[i] = key(mc.player.getInventory().getItem(i));
        next = -1;
        try {
            Files.writeString(FILE, new Gson().toJson(saved));
            message(mc, "§aZapisano pasek");
        } catch (Exception e) {
            message(mc, "§cNie udało się zapisać pliku");
        }
    }

    /** Jedna zamiana co 2 ticki, żeby serwer nadążał. */
    private void step(Minecraft mc) {
        if (next < 0 || mc.player == null || mc.gameMode == null) {
            next = -1;
            return;
        }
        if (mc.screen != null || mc.player.containerMenu != mc.player.inventoryMenu || wait-- > 0) return;
        while (next < 9) {
            int target = next++;
            if (saved[target] == null || saved[target].isEmpty()) continue;
            int source = find(mc, target);
            if (source < 0 || source == target) continue;
            // w menu ekwipunku pasek to sloty 36-44, reszta ma te same numery
            int slot = source < 9 ? 36 + source : source;
            mc.gameMode.handleInventoryMouseClick(mc.player.inventoryMenu.containerId, slot, target,
                    ClickType.SWAP, mc.player);
            wait = 2;
            return;
        }
        next = -1;
        message(mc, "§aWczytano pasek");
    }

    /** Najpierw ta sama nazwa, potem sam ten sam przedmiot (np. po zmianie zaklęć czy zużyciu). */
    private int find(Minecraft mc, int target) {
        var inventory = mc.player.getInventory();
        if (key(inventory.getItem(target)).equals(saved[target])) return target;
        String wanted = saved[target].split("\\|", 2)[0];
        int fallback = -1;
        for (int i = 0; i < 36; i++) {
            if (i < target) continue; // wcześniejsze sloty są już ułożone
            ItemStack stack = inventory.getItem(i);
            if (stack.isEmpty()) continue;
            if (key(stack).equals(saved[target])) return i;
            if (fallback < 0 && id(stack).equals(wanted)) fallback = i;
        }
        return fallback;
    }
}
