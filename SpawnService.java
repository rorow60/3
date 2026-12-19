package dev.customcreations;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;

public final class SpawnService {

    private final Store store;

    public SpawnService(CustomCreationsPlugin plugin) {
        this.store = new Store(plugin, "spawn.yml");
    }

    public void set(Location l) {
        store.yml().set("world", l.getWorld().getName());
        store.yml().set("x", l.getX());
        store.yml().set("y", l.getY());
        store.yml().set("z", l.getZ());
        store.yml().set("yaw", l.getYaw());
        store.yml().set("pitch", l.getPitch());
        store.save();
    }

    public Location get() {
        String w = store.yml().getString("world");
        World world = w == null ? null : Bukkit.getWorld(w);
        if (world == null) return Bukkit.getWorlds().get(0).getSpawnLocation();
        return new Location(world, store.yml().getDouble("x"), store.yml().getDouble("y"), store.yml().getDouble("z"),
                (float) store.yml().getDouble("yaw"), (float) store.yml().getDouble("pitch"));
    }

    public void teleport(Player p) {
        p.teleport(get());
    }
}
