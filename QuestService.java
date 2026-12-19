package dev.customcreations;

import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.NamespacedKey;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/** /quete : a quest -> a key -> open the Big Dark Chest for the custom items. */
public final class QuestService implements Listener {

    public record Def(String id, String name, String type, String target, int amount) {}

    private final CustomCreationsPlugin plugin;
    private final Store store;
    private final NamespacedKey keyTag;
    private final Map<String, Def> defs = new LinkedHashMap<>();
    private final Random random = new Random();

    public QuestService(CustomCreationsPlugin plugin) {
        this.plugin = plugin;
        this.store = new Store(plugin, "quests.yml");
        this.keyTag = CustomCreationsPlugin.key("chest_key");
        load();
    }

    public void load() {
        defs.clear();
        ConfigurationSection s = plugin.getConfig().getConfigurationSection("quests");
        if (s == null) return;
        for (String id : s.getKeys(false)) {
            ConfigurationSection q = s.getConfigurationSection(id);
            if (q == null) continue;
            defs.put(id, new Def(id, q.getString("name", id), q.getString("type", "KILL").toUpperCase(),
                    q.getString("target", "ANY").toUpperCase(), Math.max(1, q.getInt("amount", 10))));
        }
    }

    // ------------------------------------------------------------------ key item

    public ItemStack createKey() {
        ItemStack key = new ItemStack(Material.TRIPWIRE_HOOK);
        key.editMeta(m -> {
            m.displayName(Gui.text("&5Cle du Coffre Sombre"));
            m.lore(List.of(Gui.text("&7Clic droit sur le Big Dark Chest"), Gui.text("&7pour l'ouvrir.")));
            m.setEnchantmentGlintOverride(true);
            m.getPersistentDataContainer().set(keyTag, PersistentDataType.BYTE, (byte) 1);
        });
        return key;
    }

    public boolean isKey(ItemStack item) {
        return item != null && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(keyTag, PersistentDataType.BYTE);
    }

    // ------------------------------------------------------------------ quest state

    private String path(Player p, String field) {
        return "players." + p.getUniqueId() + "." + field;
    }

    public Def active(Player p) {
        String id = store.yml().getString(path(p, "quest"));
        return id == null ? null : defs.get(id);
    }

    public int progress(Player p) {
        return store.yml().getInt(path(p, "progress"), 0);
    }

    public int completed(Player p) {
        return store.yml().getInt(path(p, "completed"), 0);
    }

    public String summary(Player p) {
        Def d = active(p);
        return d == null ? "aucune" : d.name() + " " + progress(p) + "/" + d.amount();
    }

    private void start(Player p, Def d) {
        store.yml().set(path(p, "quest"), d.id());
        store.yml().set(path(p, "progress"), 0);
        store.save();
        p.sendMessage(Gui.text("&aNouvelle quete : &f" + d.name() + " &7(" + describe(d) + ")"));
    }

    private void abandon(Player p) {
        store.yml().set(path(p, "quest"), null);
        store.yml().set(path(p, "progress"), null);
        store.save();
    }

    private String describe(Def d) {
        return switch (d.type()) {
            case "KILL" -> "tuer " + d.amount() + " " + d.target();
            case "MINE" -> "miner " + d.amount() + " " + d.target();
            case "FISH" -> "pecher " + d.amount() + " poissons";
            default -> d.type() + " x" + d.amount();
        };
    }

    private void addProgress(Player p, String type, String target) {
        Def d = active(p);
        if (d == null || !d.type().equals(type)) return;
        if (!d.target().equals("ANY") && !d.target().equals(target)) return;
        int now = progress(p) + 1;
        if (now >= d.amount()) {
            abandon(p);
            store.yml().set(path(p, "completed"), completed(p) + 1);
            store.save();
            Gui.give(p, createKey());
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
            p.sendMessage(Gui.text("&6Quete terminee ! &fTu recois une &5Cle du Coffre Sombre&f. Ouvre le coffre avec un clic droit."));
        } else {
            store.yml().set(path(p, "progress"), now);
            store.save();
            if (now % 5 == 0) p.sendActionBar(Gui.text("&e" + d.name() + " : " + now + "/" + d.amount()));
        }
    }

    // ------------------------------------------------------------------ events

    @EventHandler
    public void onKill(EntityDeathEvent e) {
        Player killer = e.getEntity().getKiller();
        if (killer != null) addProgress(killer, "KILL", e.getEntityType().name());
    }

    @EventHandler(ignoreCancelled = true)
    public void onMine(BlockBreakEvent e) {
        addProgress(e.getPlayer(), "MINE", e.getBlock().getType().name());
    }

    @EventHandler
    public void onFish(PlayerFishEvent e) {
        if (e.getState() == PlayerFishEvent.State.CAUGHT_FISH) addProgress(e.getPlayer(), "FISH", "ANY");
    }

    /** Right click (with the key) near a Big Dark Chest, even if the small armor-stand hitbox is missed. */
    @EventHandler
    public void onUseKey(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Player p = e.getPlayer();
        if (!isKey(p.getInventory().getItemInMainHand())) return;
        Vector dir = p.getEyeLocation().getDirection();
        for (Entity en : p.getNearbyEntities(3.5, 3.5, 3.5)) {
            if (!(en instanceof ArmorStand stand)) continue;
            String id = stand.getPersistentDataContainer().get(plugin.standKey(), PersistentDataType.STRING);
            Creation c = plugin.creation(id);
            if (c == null || c.kind() != Creation.Kind.CHEST) continue;
            Vector to = stand.getLocation().add(0, CustomCreationsPlugin.STAND_OFFSET + 0.5, 0).toVector()
                    .subtract(p.getEyeLocation().toVector()).normalize();
            if (dir.dot(to) > 0.8) {
                e.setUseItemInHand(Event.Result.DENY);
                e.setCancelled(true);
                openChest(p, stand);
                return;
            }
        }
    }

    // ------------------------------------------------------------------ chest

    public void openChest(Player p, ArmorStand stand) {
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (!isKey(hand)) {
            p.sendMessage(Gui.text("&cIl te faut une &5Cle du Coffre Sombre&c. Fais &f/quete &cpour en gagner une."));
            return;
        }
        hand.setAmount(hand.getAmount() - 1);
        if (stand != null) plugin.animations().playAction(stand);

        ConfigurationSection loot = plugin.getConfig().getConfigurationSection("chest.loot");
        int rolls = Math.max(1, plugin.getConfig().getInt("chest.rolls", 2));
        List<String> ids = new ArrayList<>();
        int total = 0;
        if (loot != null) {
            for (String id : loot.getKeys(false)) {
                if (plugin.creation(id) != null && loot.getInt(id) > 0) {
                    ids.add(id);
                    total += loot.getInt(id);
                }
            }
        }
        for (int i = 0; i < rolls && total > 0; i++) {
            int r = random.nextInt(total);
            for (String id : ids) {
                r -= loot.getInt(id);
                if (r < 0) {
                    Creation c = plugin.creation(id);
                    Gui.give(p, plugin.createItem(c, 1));
                    p.sendMessage(Gui.text("&6Tu obtiens : &f" + c.name()));
                    break;
                }
            }
        }
        int min = plugin.getConfig().getInt("chest.money-min", 100);
        int max = Math.max(min, plugin.getConfig().getInt("chest.money-max", 500));
        int money = min + random.nextInt(max - min + 1);
        plugin.economy().add(p.getUniqueId(), money);
        p.sendMessage(Gui.text("&6+ " + plugin.economy().format(money)));
        p.playSound(p.getLocation(), Sound.BLOCK_ENDER_CHEST_OPEN, 1f, 1f);
    }

    // ------------------------------------------------------------------ GUI

    public void openGui(Player p) {
        Gui g = new Gui("Quetes", 3);
        Def d = active(p);
        if (d == null) {
            g.set(11, Gui.item(Material.WRITABLE_BOOK, "&aNouvelle quete", "&7Clique pour recevoir une quete."), ev -> {
                List<Def> list = new ArrayList<>(defs.values());
                if (list.isEmpty()) {
                    p.sendMessage(Gui.text("&cAucune quete configuree."));
                    return;
                }
                start(p, list.get(random.nextInt(list.size())));
                openGui(p);
            });
        } else {
            int prog = progress(p);
            int bars = 10;
            int filled = Math.min(bars, prog * bars / d.amount());
            String bar = "&a" + "|".repeat(filled) + "&7" + "|".repeat(bars - filled);
            g.set(11, Gui.item(Material.BOOK, "&e" + d.name(), "&7" + describe(d), bar + " &f" + prog + "/" + d.amount()));
            g.set(15, Gui.item(Material.BARRIER, "&cAbandonner", "&7Annule la quete en cours."), ev -> {
                abandon(p);
                openGui(p);
            });
        }
        g.set(13, Gui.item(Material.TRIPWIRE_HOOK, "&5Cle du Coffre Sombre",
                "&7Termine une quete pour gagner une cle.", "&7Utilise-la sur le Big Dark Chest.",
                "&7Quetes terminees : &f" + completed(p)));
        g.fill(Material.GRAY_STAINED_GLASS_PANE);
        g.open(p);
    }
}
