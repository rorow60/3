package dev.customcreations;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/** Asks a player to type something in chat (works with Bedrock too). */
public final class Prompts implements Listener {

    private final CustomCreationsPlugin plugin;
    private final Map<UUID, Consumer<String>> waiting = new HashMap<>();

    public Prompts(CustomCreationsPlugin plugin) {
        this.plugin = plugin;
    }

    public void ask(Player p, String message, Consumer<String> callback) {
        p.closeInventory();
        waiting.put(p.getUniqueId(), callback);
        p.sendMessage(Gui.text("&e" + message + " &7(tape &fannuler&7 pour abandonner)"));
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent e) {
        Consumer<String> cb = waiting.remove(e.getPlayer().getUniqueId());
        if (cb == null) return;
        e.setCancelled(true);
        String msg = PlainTextComponentSerializer.plainText().serialize(e.message()).trim();
        Player p = e.getPlayer();
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (msg.equalsIgnoreCase("annuler")) {
                p.sendMessage(Component.text("Annule."));
            } else {
                cb.accept(msg);
            }
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        waiting.remove(e.getPlayer().getUniqueId());
    }
}
