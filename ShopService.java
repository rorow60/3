package dev.customcreations;

import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

/** /shop (buy), /sell (sell to the server) and /ah (player auction house). */
public final class ShopService {

    public record Entry(String key, String type, String value, double buy, double sell) {}

    private final CustomCreationsPlugin plugin;
    private final Store shop;
    private final Store auctions;

    public ShopService(CustomCreationsPlugin plugin) {
        this.plugin = plugin;
        this.shop = new Store(plugin, "shop.yml");
        this.auctions = new Store(plugin, "auctions.yml");
        if (!shop.yml().contains("items")) defaults();
    }

    private void defaults() {
        String[][] vanilla = {
                {"BREAD", "10", "2"}, {"COOKED_BEEF", "15", "4"}, {"TORCH", "4", "1"}, {"OAK_LOG", "8", "2"},
                {"COBBLESTONE", "3", "1"}, {"COAL", "12", "4"}, {"IRON_INGOT", "40", "15"},
                {"GOLD_INGOT", "60", "25"}, {"REDSTONE", "10", "3"}, {"EMERALD", "150", "60"},
                {"DIAMOND", "400", "150"}, {"ARROW", "3", "1"}, {"ENDER_PEARL", "80", "20"},
                {"GOLDEN_APPLE", "250", "60"}};
        for (String[] v : vanilla) put("material", v[0], Double.parseDouble(v[1]), Double.parseDouble(v[2]));
        for (Creation c : plugin.creations()) {
            double price = switch (c.kind()) {
                case FURNITURE -> 300;
                case PET -> 1500;
                case WEAPON, TOOL, ROD -> 5000;
                case CHEST -> 0; // not sold by default
            };
            if (price > 0) put("creation", c.id(), price, 0);
        }
        shop.save();
    }

    private void put(String type, String value, double buy, double sell) {
        String key = "i" + (shop.yml().getConfigurationSection("items") == null ? 0
                : shop.yml().getConfigurationSection("items").getKeys(false).size()) + "_" + System.nanoTime() % 100000;
        shop.yml().set("items." + key + ".type", type);
        shop.yml().set("items." + key + ".value", value);
        shop.yml().set("items." + key + ".buy", buy);
        shop.yml().set("items." + key + ".sell", sell);
    }

    public void addEntry(ItemStack hand, double buy, double sell) {
        Creation c = plugin.creationOf(hand);
        if (c != null) put("creation", c.id(), buy, sell);
        else put("material", hand.getType().name(), buy, sell);
        shop.save();
    }

    public void removeEntry(String key) {
        shop.yml().set("items." + key, null);
        shop.save();
    }

    public List<Entry> entries() {
        List<Entry> out = new ArrayList<>();
        ConfigurationSection s = shop.yml().getConfigurationSection("items");
        if (s == null) return out;
        for (String k : s.getKeys(false)) {
            ConfigurationSection e = s.getConfigurationSection(k);
            if (e == null) continue;
            out.add(new Entry(k, e.getString("type", "material"), e.getString("value", "STONE"),
                    e.getDouble("buy"), e.getDouble("sell")));
        }
        return out;
    }

    public ItemStack stack(Entry e) {
        if (e.type().equals("creation")) {
            Creation c = plugin.creation(e.value());
            return c == null ? null : plugin.createItem(c, 1);
        }
        Material m = Material.matchMaterial(e.value());
        return m == null ? null : new ItemStack(m);
    }

    private double sellPrice(ItemStack item) {
        Creation c = plugin.creationOf(item);
        for (Entry e : entries()) {
            if (e.sell() <= 0) continue;
            if (c != null ? (e.type().equals("creation") && e.value().equals(c.id()))
                    : (e.type().equals("material") && e.value().equalsIgnoreCase(item.getType().name()))) {
                return e.sell() * item.getAmount();
            }
        }
        return 0;
    }

    // ------------------------------------------------------------------ /shop

    public void openShop(Player p, int page) {
        List<Entry> list = new ArrayList<>();
        for (Entry e : entries()) if (e.buy() > 0 && stack(e) != null) list.add(e);
        int pages = Math.max(1, (list.size() + 44) / 45);
        int pg = Math.max(0, Math.min(page, pages - 1));
        Gui g = new Gui("Boutique (" + (pg + 1) + "/" + pages + ")", 6);
        for (int i = 0; i < 45; i++) {
            int idx = pg * 45 + i;
            if (idx >= list.size()) break;
            Entry e = list.get(idx);
            ItemStack it = stack(e);
            boolean stackable = it.getMaxStackSize() > 1;
            it.editMeta(m -> m.lore(List.of(Gui.text("&7Prix : &e" + plugin.economy().format(e.buy())),
                    Gui.text("&7Clic : acheter 1"), Gui.text(stackable ? "&7Maj+clic : acheter 16" : "&8(un seul par achat)"))));
            g.set(i, it, ev -> {
                buy(p, e, ev.isShiftClick() && stackable ? 16 : 1);
                openShop(p, pg);
            });
        }
        g.set(45, Gui.item(Material.ARROW, "&fPage precedente"), ev -> openShop(p, pg - 1));
        g.set(49, Gui.item(Material.GOLD_INGOT, "&6Ton argent",
                "&e" + plugin.economy().format(plugin.economy().get(p.getUniqueId())), "&7/sell pour vendre, /ah pour l'hotel des ventes"));
        g.set(53, Gui.item(Material.ARROW, "&fPage suivante"), ev -> openShop(p, pg + 1));
        g.fill(Material.GRAY_STAINED_GLASS_PANE);
        g.open(p);
    }

    private void buy(Player p, Entry e, int amount) {
        double cost = e.buy() * amount;
        if (!plugin.economy().take(p.getUniqueId(), cost)) {
            p.sendMessage(Gui.text("&cPas assez d'argent (" + plugin.economy().format(cost) + " requis)."));
            return;
        }
        ItemStack s = stack(e);
        s.setAmount(amount);
        Gui.give(p, s);
        p.sendMessage(Gui.text("&aAchete pour &e" + plugin.economy().format(cost)));
    }

    // ------------------------------------------------------------------ /sell

    public void sellHand(Player p) {
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (hand.getType().isAir()) {
            p.sendMessage(Gui.text("&cTu n'as rien en main."));
            return;
        }
        double price = sellPrice(hand);
        if (price <= 0) {
            p.sendMessage(Gui.text("&cCet objet ne peut pas etre vendu au serveur (essaie /ah sell)."));
            return;
        }
        p.getInventory().setItemInMainHand(null);
        plugin.economy().add(p.getUniqueId(), price);
        p.sendMessage(Gui.text("&aVendu pour &e" + plugin.economy().format(price)));
    }

    public void openSell(Player p) {
        Gui g = new Gui("Vendre au serveur", 3);
        g.editable(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17);
        g.set(22, Gui.item(Material.EMERALD, "&aVendre", "&7Vend les objets deposes ci-dessus.",
                "&7Les objets invendables te sont rendus."), ev -> {
            double total = 0;
            for (int i = 0; i < 18; i++) {
                ItemStack it = g.getInventory().getItem(i);
                if (it == null || it.getType().isAir()) continue;
                double price = sellPrice(it);
                if (price > 0) {
                    total += price;
                    g.getInventory().setItem(i, null);
                }
            }
            if (total > 0) {
                plugin.economy().add(p.getUniqueId(), total);
                p.sendMessage(Gui.text("&aVendu pour &e" + plugin.economy().format(total)));
            } else {
                p.sendMessage(Gui.text("&cRien a vendre."));
            }
        });
        g.set(26, Gui.item(Material.GOLD_INGOT, "&6Ton argent", "&e" + plugin.economy().format(plugin.economy().get(p.getUniqueId()))));
        g.fill(Material.GRAY_STAINED_GLASS_PANE);
        g.onClose(ev -> {
            for (int i = 0; i < 18; i++) {
                ItemStack it = g.getInventory().getItem(i);
                if (it != null && !it.getType().isAir()) Gui.give(p, it);
            }
        });
        g.open(p);
    }

    // ------------------------------------------------------------------ /ah

    private static String encode(ItemStack item) {
        return Base64.getEncoder().encodeToString(item.serializeAsBytes());
    }

    private static ItemStack decode(String s) {
        return ItemStack.deserializeBytes(Base64.getDecoder().decode(s));
    }

    public void ahSell(Player p, double price) {
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (hand.getType().isAir()) {
            p.sendMessage(Gui.text("&cTu n'as rien en main."));
            return;
        }
        if (price <= 0) {
            p.sendMessage(Gui.text("&cPrix invalide."));
            return;
        }
        int max = plugin.getConfig().getInt("ah.max-listings", 10);
        int mine = 0;
        ConfigurationSection s = auctions.yml().getConfigurationSection("auctions");
        if (s != null) {
            for (String k : s.getKeys(false)) {
                if (p.getUniqueId().toString().equals(s.getString(k + ".seller"))) mine++;
            }
        }
        if (mine >= max) {
            p.sendMessage(Gui.text("&cTu as deja " + max + " annonces."));
            return;
        }
        int id = auctions.yml().getInt("counter", 0) + 1;
        auctions.yml().set("counter", id);
        String k = "auctions.a" + id;
        auctions.yml().set(k + ".seller", p.getUniqueId().toString());
        auctions.yml().set(k + ".sellerName", p.getName());
        auctions.yml().set(k + ".price", price);
        auctions.yml().set(k + ".item", encode(hand));
        auctions.save();
        p.getInventory().setItemInMainHand(null);
        p.sendMessage(Gui.text("&aAnnonce creee a &e" + plugin.economy().format(price)));
    }

    public void openAh(Player p, int page) {
        ConfigurationSection s = auctions.yml().getConfigurationSection("auctions");
        List<String> keys = s == null ? new ArrayList<>() : new ArrayList<>(s.getKeys(false));
        int pages = Math.max(1, (keys.size() + 44) / 45);
        int pg = Math.max(0, Math.min(page, pages - 1));
        Gui g = new Gui("Hotel des ventes (" + (pg + 1) + "/" + pages + ")", 6);
        for (int i = 0; i < 45; i++) {
            int idx = pg * 45 + i;
            if (idx >= keys.size()) break;
            String key = keys.get(idx);
            String base = "auctions." + key;
            ItemStack item;
            try {
                item = decode(auctions.yml().getString(base + ".item", ""));
            } catch (Exception ex) {
                continue;
            }
            double price = auctions.yml().getDouble(base + ".price");
            String seller = auctions.yml().getString(base + ".seller", "");
            boolean own = seller.equals(p.getUniqueId().toString());
            ItemStack shown = item.clone();
            shown.editMeta(m -> {
                List<Component> lore = m.lore() == null ? new ArrayList<>() : new ArrayList<>(m.lore());
                lore.add(Gui.text("&7Vendeur : &f" + auctions.yml().getString(base + ".sellerName", "?")));
                lore.add(Gui.text("&7Prix : &e" + plugin.economy().format(price)));
                lore.add(Gui.text(own ? "&cClic : retirer ton annonce" : "&aClic : acheter"));
                m.lore(lore);
            });
            g.set(i, shown, ev -> {
                if (!auctions.yml().contains(base)) {
                    openAh(p, pg);
                    return;
                }
                if (own) {
                    auctions.yml().set(base, null);
                    auctions.save();
                    Gui.give(p, item);
                } else if (plugin.economy().take(p.getUniqueId(), price)) {
                    auctions.yml().set(base, null);
                    auctions.save();
                    plugin.economy().add(UUID.fromString(seller), price);
                    Gui.give(p, item);
                    p.sendMessage(Gui.text("&aAchete pour &e" + plugin.economy().format(price)));
                    Player sp = plugin.getServer().getPlayer(UUID.fromString(seller));
                    if (sp != null) sp.sendMessage(Gui.text("&a" + p.getName() + " t'a achete un objet : +" + plugin.economy().format(price)));
                } else {
                    p.sendMessage(Gui.text("&cPas assez d'argent."));
                }
                openAh(p, pg);
            });
        }
        g.set(45, Gui.item(Material.ARROW, "&fPage precedente"), ev -> openAh(p, pg - 1));
        g.set(49, Gui.item(Material.GOLD_INGOT, "&6Ton argent", "&e" + plugin.economy().format(plugin.economy().get(p.getUniqueId())),
                "&7/ah sell <prix> pour vendre l'objet en main"));
        g.set(53, Gui.item(Material.ARROW, "&fPage suivante"), ev -> openAh(p, pg + 1));
        g.fill(Material.GRAY_STAINED_GLASS_PANE);
        g.open(p);
    }
}
