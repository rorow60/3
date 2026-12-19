package dev.customcreations;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/** Chest-style menu. Chest inventories work for Java and Bedrock (Geyser) players. */
public final class Gui implements InventoryHolder {

    final Map<Integer, Consumer<InventoryClickEvent>> actions = new HashMap<>();
    final Set<Integer> editable = new HashSet<>();
    Consumer<InventoryCloseEvent> onClose;
    private final Inventory inventory;

    public Gui(String title, int rows) {
        this.inventory = Bukkit.createInventory(this, rows * 9, text(title));
    }

    public Gui set(int slot, ItemStack item, Consumer<InventoryClickEvent> action) {
        inventory.setItem(slot, item);
        if (action != null) actions.put(slot, action);
        return this;
    }

    public Gui set(int slot, ItemStack item) {
        return set(slot, item, null);
    }

    public Gui editable(int... slots) {
        for (int s : slots) editable.add(s);
        return this;
    }

    public Gui onClose(Consumer<InventoryCloseEvent> c) {
        this.onClose = c;
        return this;
    }

    public Gui fill(Material pane) {
        ItemStack filler = item(pane, " ");
        for (int i = 0; i < inventory.getSize(); i++) {
            if (!editable.contains(i) && inventory.getItem(i) == null) inventory.setItem(i, filler);
        }
        return this;
    }

    public Inventory getInventory() {
        return inventory;
    }

    /** Opens next tick (safe from inside click handlers, also on Bedrock). */
    public void open(Player p) {
        Bukkit.getScheduler().runTask(CustomCreationsPlugin.get(), () -> p.openInventory(inventory));
    }

    // ------------------------------------------------------------------ helpers

    public static Component text(String s) {
        return LegacyComponentSerializer.legacyAmpersand().deserialize(s).decoration(TextDecoration.ITALIC, false);
    }

    public static ItemStack item(Material m, String name, String... lore) {
        ItemStack it = new ItemStack(m);
        it.editMeta(meta -> {
            meta.displayName(text(name));
            if (lore.length > 0) {
                List<Component> l = new ArrayList<>();
                for (String s : lore) l.add(text(s));
                meta.lore(l);
            }
        });
        return it;
    }

    public static void give(Player p, ItemStack item) {
        for (ItemStack left : p.getInventory().addItem(item).values()) {
            p.getWorld().dropItemNaturally(p.getLocation(), left);
        }
    }
}
