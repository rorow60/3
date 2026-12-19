package dev.customcreations;

import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;

/** Small YAML data file in the plugin folder. */
public final class Store {

    private final CustomCreationsPlugin plugin;
    private final File file;
    private final YamlConfiguration yml;

    public Store(CustomCreationsPlugin plugin, String name) {
        this.plugin = plugin;
        plugin.getDataFolder().mkdirs();
        this.file = new File(plugin.getDataFolder(), name);
        this.yml = YamlConfiguration.loadConfiguration(file);
    }

    public YamlConfiguration yml() {
        return yml;
    }

    public void save() {
        try {
            yml.save(file);
        } catch (IOException ex) {
            plugin.getLogger().severe("Sauvegarde de " + file.getName() + " impossible : " + ex.getMessage());
        }
    }
}
