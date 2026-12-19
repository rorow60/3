package dev.customcreations;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ShapedRecipe;

import java.util.ArrayList;
import java.util.List;

/** Recettes de craft (survie), lues dans config.yml > recipes. */
public final class RecipeService implements Listener {

    private final CustomCreationsPlugin plugin;
    private final List<NamespacedKey> keys = new ArrayList<>();

    public RecipeService(CustomCreationsPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        stop();
        ConfigurationSection root = plugin.getConfig().getConfigurationSection("recipes");
        if (root == null || !root.getBoolean("enabled", true)) return;

        for (Creation c : plugin.creations()) {
            ConfigurationSection s = root.getConfigurationSection(c.id());
            if (s == null) continue;
            List<String> shape = s.getStringList("shape");
            ConfigurationSection ing = s.getConfigurationSection("ingredients");
            if (shape.isEmpty() || ing == null) continue;
            try {
                NamespacedKey key = CustomCreationsPlugin.key("recipe_" + c.id());
                Bukkit.removeRecipe(key);
                ShapedRecipe recipe = new ShapedRecipe(key, plugin.createItem(c, 1));
                recipe.shape(shape.toArray(new String[0]));
                for (String k : ing.getKeys(false)) {
                    Material m = Material.matchMaterial(ing.getString(k, ""));
                    if (m == null) throw new IllegalArgumentException("materiau inconnu : " + ing.getString(k));
                    recipe.setIngredient(k.charAt(0), m);
                }
                Bukkit.addRecipe(recipe);
                keys.add(key);
            } catch (Exception ex) {
                plugin.getLogger().warning("Recette '" + c.id() + "' ignoree : " + ex.getMessage());
            }
        }
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        plugin.getLogger().info(keys.size() + " recettes de craft enregistrees.");
    }

    public void stop() {
        HandlerList.unregisterAll(this);
        for (NamespacedKey k : keys) Bukkit.removeRecipe(k);
        keys.clear();
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        if (!keys.isEmpty()) e.getPlayer().discoverRecipes(keys);
    }
}
