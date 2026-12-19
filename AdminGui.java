package dev.customcreations;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** /opconfig : crafts, scoreboard, shop and options, all from chest menus. */
public final class AdminGui {

    private static final int[] GRID = {10, 11, 12, 19, 20, 21, 28, 29, 30};

    private final CustomCreationsPlugin plugin;

    public AdminGui(CustomCreationsPlugin plugin) {
        this.plugin = plugin;
    }

    // ------------------------------------------------------------------ main

    public void openMain(Player p) {
        Gui g = new Gui("Configuration admin", 3);
        g.set(10, Gui.item(Material.CRAFTING_TABLE, "&eCrafts", "&7Modifier les recettes des objets"), e -> openCrafts(p));
        g.set(12, Gui.item(Material.OAK_SIGN, "&eScoreboard", "&7Titre, lignes, on/off"), e -> openScoreboard(p));
        g.set(14, Gui.item(Material.EMERALD, "&eBoutique", "&7Ajouter / retirer des objets du /shop"), e -> openShop(p));
        g.set(16, Gui.item(Material.COMPARATOR, "&eOptions", "&7Canne, coffre, argent, outils 3x3"), e -> openOptions(p));
        g.set(22, Gui.item(Material.CHEST, "&bMenu de tous les objets", "&7Prendre n'importe quel objet"), e -> openCreative(p));
        g.fill(Material.GRAY_STAINED_GLASS_PANE);
        g.open(p);
    }

    // ------------------------------------------------------------------ creative-like menu

    public void openCreative(Player p) {
        Gui g = new Gui("Tous les objets", 6);
        int i = 0;
        for (Creation c : plugin.creations()) {
            if (i >= 45) break;
            g.set(i++, plugin.createItem(c, 1), e -> Gui.give(p, plugin.createItem(c, 1)));
        }
        g.set(49, Gui.item(Material.ARROW, "&fRetour"), e -> openMain(p));
        g.fill(Material.GRAY_STAINED_GLASS_PANE);
        g.open(p);
    }

    // ------------------------------------------------------------------ crafts

    private void openCrafts(Player p) {
        Gui g = new Gui("Crafts : choisis un objet", 6);
        int i = 0;
        for (Creation c : plugin.creations()) {
            if (i >= 45) break;
            ItemStack it = plugin.createItem(c, 1);
            boolean has = plugin.getConfig().contains("recipes." + c.id() + ".shape");
            it.editMeta(m -> m.lore(List.of(Gui.text(has ? "&aRecette definie" : "&7Pas de recette"), Gui.text("&eClic : modifier"))));
            g.set(i++, it, e -> openRecipe(p, c));
        }
        g.set(49, Gui.item(Material.ARROW, "&fRetour"), e -> openMain(p));
        g.fill(Material.GRAY_STAINED_GLASS_PANE);
        g.open(p);
    }

    private void openRecipe(Player p, Creation c) {
        Gui g = new Gui("Recette : " + c.name(), 5);
        g.editable(GRID);
        // show the current recipe as text only (never as real items, to avoid free-item duplication)
        ConfigurationSection r = plugin.getConfig().getConfigurationSection("recipes." + c.id());
        List<String> shown = new ArrayList<>();
        if (r == null) {
            shown.add("&7Aucune recette");
        } else {
            shown.add("&7Recette actuelle :");
            for (String line : r.getStringList("shape")) shown.add("&8" + line.replace(' ', '.'));
            ConfigurationSection ing = r.getConfigurationSection("ingredients");
            if (ing != null) {
                for (String k : ing.getKeys(false)) shown.add("&7" + k + " = &f" + ing.getString(k));
            }
        }
        ItemStack result = plugin.createItem(c, 1);
        result.editMeta(m -> m.lore(shown.stream().map(Gui::text).toList()));
        g.set(24, result);
        g.set(40, Gui.item(Material.LIME_DYE, "&aEnregistrer", "&7Pose les ingredients dans la grille 3x3", "&7(ils te sont rendus ensuite)"), e -> {
            saveRecipe(p, c, g);
            p.closeInventory();
            plugin.getServer().getScheduler().runTask(plugin, () -> openCrafts(p));
        });
        g.set(38, Gui.item(Material.RED_DYE, "&cSupprimer la recette"), e -> {
            plugin.getConfig().set("recipes." + c.id(), null);
            plugin.saveConfig();
            plugin.recipes().start();
            p.closeInventory();
            plugin.getServer().getScheduler().runTask(plugin, () -> openCrafts(p));
        });
        g.set(36, Gui.item(Material.ARROW, "&fRetour sans enregistrer"), e -> {
            p.closeInventory();
            plugin.getServer().getScheduler().runTask(plugin, () -> openCrafts(p));
        });
        g.fill(Material.GRAY_STAINED_GLASS_PANE);
        g.onClose(ev -> {
            for (int slot : GRID) {
                ItemStack it = g.getInventory().getItem(slot);
                if (it != null && !it.getType().isAir()) Gui.give(p, it);
                g.getInventory().setItem(slot, null);
            }
        });
        g.open(p);
    }

    private void saveRecipe(Player p, Creation c, Gui g) {
        Material[][] grid = new Material[3][3];
        int minR = 3, maxR = -1, minC = 3, maxC = -1;
        for (int i = 0; i < 9; i++) {
            ItemStack it = g.getInventory().getItem(GRID[i]);
            if (it == null || it.getType().isAir()) continue;
            int row = i / 3, col = i % 3;
            grid[row][col] = it.getType();
            minR = Math.min(minR, row);
            maxR = Math.max(maxR, row);
            minC = Math.min(minC, col);
            maxC = Math.max(maxC, col);
        }
        if (maxR < 0) {
            p.sendMessage(Gui.text("&cGrille vide : recette non modifiee."));
            return;
        }
        Map<Material, Character> letters = new LinkedHashMap<>();
        List<String> shape = new ArrayList<>();
        for (int row = minR; row <= maxR; row++) {
            StringBuilder sb = new StringBuilder();
            for (int col = minC; col <= maxC; col++) {
                Material m = grid[row][col];
                if (m == null) {
                    sb.append(' ');
                } else {
                    char ch = letters.computeIfAbsent(m, k -> (char) ('A' + letters.size()));
                    sb.append(ch);
                }
            }
            shape.add(sb.toString());
        }
        String base = "recipes." + c.id();
        plugin.getConfig().set(base, null);
        plugin.getConfig().set(base + ".shape", shape);
        for (Map.Entry<Material, Character> en : letters.entrySet()) {
            plugin.getConfig().set(base + ".ingredients." + en.getValue(), en.getKey().name());
        }
        plugin.saveConfig();
        plugin.recipes().start();
        p.sendMessage(Gui.text("&aRecette de &f" + c.name() + " &aenregistree."));
    }

    // ------------------------------------------------------------------ scoreboard

    private void openScoreboard(Player p) {
        Gui g = new Gui("Scoreboard", 3);
        boolean on = plugin.getConfig().getBoolean("scoreboard.enabled", true);
        List<String> lines = plugin.getConfig().getStringList("scoreboard.lines");
        List<String> lore = new ArrayList<>();
        lore.add("&7Titre : &f" + plugin.getConfig().getString("scoreboard.title", ""));
        for (String l : lines) lore.add("&8- &f" + l);
        g.set(4, Gui.item(Material.OAK_SIGN, "&eApercu", lore.toArray(new String[0])));
        g.set(10, Gui.item(on ? Material.LIME_DYE : Material.GRAY_DYE, on ? "&aActive (clic = desactiver)" : "&cDesactive (clic = activer)"), e -> {
            plugin.getConfig().set("scoreboard.enabled", !on);
            plugin.saveConfig();
            openScoreboard(p);
        });
        g.set(12, Gui.item(Material.NAME_TAG, "&eChanger le titre", "&7Codes couleur avec &"), e ->
                plugin.prompts().ask(p, "Nouveau titre du scoreboard :", t -> {
                    plugin.getConfig().set("scoreboard.title", t);
                    plugin.saveConfig();
                    openScoreboard(p);
                }));
        g.set(14, Gui.item(Material.PAPER, "&eAjouter une ligne", "&7Variables : %player% %balance%", "&7%online% %quest% %completed%"), e ->
                plugin.prompts().ask(p, "Texte de la nouvelle ligne :", t -> {
                    List<String> l = new ArrayList<>(plugin.getConfig().getStringList("scoreboard.lines"));
                    if (l.size() < 15) l.add(t);
                    plugin.getConfig().set("scoreboard.lines", l);
                    plugin.saveConfig();
                    openScoreboard(p);
                }));
        g.set(16, Gui.item(Material.BARRIER, "&cSupprimer la derniere ligne"), e -> {
            List<String> l = new ArrayList<>(plugin.getConfig().getStringList("scoreboard.lines"));
            if (!l.isEmpty()) l.remove(l.size() - 1);
            plugin.getConfig().set("scoreboard.lines", l);
            plugin.saveConfig();
            openScoreboard(p);
        });
        g.set(22, Gui.item(Material.ARROW, "&fRetour"), e -> openMain(p));
        g.fill(Material.GRAY_STAINED_GLASS_PANE);
        g.open(p);
    }

    // ------------------------------------------------------------------ shop

    private void openShop(Player p) {
        Gui g = new Gui("Boutique : admin", 6);
        int i = 0;
        for (ShopService.Entry en : plugin.shop().entries()) {
            if (i >= 45) break;
            ItemStack it = plugin.shop().stack(en);
            if (it == null) continue;
            it.editMeta(m -> m.lore(List.of(
                    Gui.text("&7Achat : &e" + en.buy() + " &7| Vente : &e" + en.sell()),
                    Gui.text("&cClic droit : retirer"))));
            g.set(i++, it, e -> {
                if (e.isRightClick()) {
                    plugin.shop().removeEntry(en.key());
                    openShop(p);
                }
            });
        }
        g.set(49, Gui.item(Material.LIME_DYE, "&aAjouter l'objet en main", "&7Tu choisiras prix d'achat et de vente"), e -> {
            ItemStack hand = p.getInventory().getItemInMainHand().clone();
            if (hand.getType().isAir()) {
                p.sendMessage(Gui.text("&cTiens un objet en main d'abord."));
                return;
            }
            plugin.prompts().ask(p, "Prix d'ACHAT dans le shop (0 = non vendu aux joueurs) :", a -> {
                double buy = parse(a);
                plugin.prompts().ask(p, "Prix de VENTE au serveur avec /sell (0 = non achete) :", b -> {
                    plugin.shop().addEntry(hand, buy, parse(b));
                    openShop(p);
                });
            });
        });
        g.set(53, Gui.item(Material.ARROW, "&fRetour"), e -> openMain(p));
        g.fill(Material.GRAY_STAINED_GLASS_PANE);
        g.open(p);
    }

    private static double parse(String s) {
        try {
            return Math.max(0, Double.parseDouble(s.replace(',', '.')));
        } catch (NumberFormatException ex) {
            return 0;
        }
    }

    // ------------------------------------------------------------------ options

    private void openOptions(Player p) {
        Gui g = new Gui("Options", 3);
        option(g, p, 10, Material.FISHING_ROD, "Canne : poissons par peche", "rod.multiplier", 3, 1, 1, 20);
        option(g, p, 12, Material.CHEST, "Coffre : objets par cle", "chest.rolls", 2, 1, 1, 10);
        option(g, p, 14, Material.GOLD_INGOT, "Argent de depart", "economy.start-balance", 100, 50, 0, 100000);
        boolean area = plugin.getConfig().getBoolean("tools.area-3x3", true);
        g.set(16, Gui.item(Material.NETHERITE_PICKAXE, area ? "&aOutils 3x3 : actif" : "&cOutils 3x3 : inactif", "&7Clic : basculer"), e -> {
            plugin.getConfig().set("tools.area-3x3", !area);
            plugin.saveConfig();
            openOptions(p);
        });
        g.set(22, Gui.item(Material.ARROW, "&fRetour"), e -> openMain(p));
        g.fill(Material.GRAY_STAINED_GLASS_PANE);
        g.open(p);
    }

    private void option(Gui g, Player p, int slot, Material icon, String label, String path, int def, int step, int min, int max) {
        int v = plugin.getConfig().getInt(path, def);
        g.set(slot, Gui.item(icon, "&e" + label, "&7Valeur : &f" + v, "&7Clic gauche : +" + step, "&7Clic droit : -" + step), e -> {
            int nv = Math.max(min, Math.min(max, v + (e.isRightClick() ? -step : step)));
            plugin.getConfig().set(path, nv);
            plugin.saveConfig();
            openOptions(p);
        });
    }
}
