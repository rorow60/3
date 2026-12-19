package dev.customcreations;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;

import java.util.function.Consumer;

public final class GuiListener implements Listener {

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        Inventory top = e.getView().getTopInventory();
        if (!(top.getHolder() instanceof Gui g)) return;
        if (e.getClickedInventory() == null) return;
        if (e.getClickedInventory() == top) {
            Consumer<InventoryClickEvent> a = g.actions.get(e.getSlot());
            if (a != null) {
                e.setCancelled(true);
                a.accept(e);
                return;
            }
            if (!g.editable.contains(e.getSlot())) e.setCancelled(true);
        } else if (e.getAction() == InventoryAction.COLLECT_TO_CURSOR) {
            e.setCancelled(true);
        } else if (e.isShiftClick() && g.editable.isEmpty()) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        Inventory top = e.getView().getTopInventory();
        if (!(top.getHolder() instanceof Gui g)) return;
        for (int s : e.getRawSlots()) {
            if (s < top.getSize() && !g.editable.contains(s)) {
                e.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (e.getInventory().getHolder() instanceof Gui g && g.onClose != null) g.onClose.accept(e);
    }
}
