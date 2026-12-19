package dev.customcreations;

import java.util.Locale;
import java.util.UUID;

/** Simple built-in money (balances.yml). */
public final class EconomyService {

    private final CustomCreationsPlugin plugin;
    private final Store store;

    public EconomyService(CustomCreationsPlugin plugin) {
        this.plugin = plugin;
        this.store = new Store(plugin, "balances.yml");
    }

    public double get(UUID id) {
        String k = id.toString();
        return store.yml().contains(k) ? store.yml().getDouble(k)
                : plugin.getConfig().getDouble("economy.start-balance", 100.0);
    }

    public void set(UUID id, double v) {
        store.yml().set(id.toString(), Math.max(0, Math.round(v * 100.0) / 100.0));
        store.save();
    }

    public void add(UUID id, double v) {
        set(id, get(id) + v);
    }

    public boolean take(UUID id, double v) {
        if (get(id) + 1e-9 < v) return false;
        set(id, get(id) - v);
        return true;
    }

    public String format(double v) {
        return String.format(Locale.US, "%.2f", v) + plugin.getConfig().getString("economy.symbol", "$");
    }
}
