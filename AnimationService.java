package dev.customcreations;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.ArmorStand;
import org.bukkit.persistence.PersistentDataType;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Plays the Blockbench animations by swapping pre-baked keyframe models on the armor stand's head.
 * Works for Java and Bedrock (Geyser) because each frame is just another custom item.
 * Roles: ambient (loops), walk (pets, while moving), action (played once on demand).
 */
public final class AnimationService {

    private static final class State {
        String role = "";
        int frame;
        int ticks;
        int actionLeft;
        boolean moving;
        boolean showingFrame;
    }

    private final CustomCreationsPlugin plugin;
    private final Map<UUID, ArmorStand> stands = new HashMap<>();
    private final Map<UUID, State> states = new HashMap<>();

    public AnimationService(CustomCreationsPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        for (World w : Bukkit.getWorlds()) {
            for (ArmorStand s : w.getEntitiesByClass(ArmorStand.class)) track(s);
        }
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 20L, 2L);
    }

    private Creation creationOf(ArmorStand s) {
        return plugin.creation(s.getPersistentDataContainer().get(plugin.standKey(), PersistentDataType.STRING));
    }

    public void track(ArmorStand s) {
        Creation c = creationOf(s);
        if (c == null || c.anims().isEmpty()) return;
        stands.put(s.getUniqueId(), s);
        states.computeIfAbsent(s.getUniqueId(), k -> new State());
    }

    public void forget(ArmorStand s) {
        stands.remove(s.getUniqueId());
        states.remove(s.getUniqueId());
    }

    public void setMoving(ArmorStand s, boolean moving) {
        State st = states.get(s.getUniqueId());
        if (st != null) st.moving = moving;
    }

    /** Plays the "action" animation once (apples falling, bush rustling, chest opening). */
    public void playAction(ArmorStand s) {
        Creation c = creationOf(s);
        if (c == null) return;
        Creation.Anim a = c.anims().get("action");
        if (a == null) return;
        track(s);
        State st = states.get(s.getUniqueId());
        if (st != null && st.actionLeft <= 0) {
            st.actionLeft = a.frames();
            st.role = "";
        }
    }

    private void tick() {
        if (!plugin.getConfig().getBoolean("animations.enabled", true)) return;
        double range = plugin.getConfig().getDouble("animations.view-distance", 48.0);
        Iterator<Map.Entry<UUID, ArmorStand>> it = stands.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, ArmorStand> en = it.next();
            ArmorStand s = en.getValue();
            if (!s.isValid()) {
                states.remove(en.getKey());
                it.remove();
                continue;
            }
            State st = states.get(en.getKey());
            Creation c = creationOf(s);
            if (st == null || c == null) continue;
            if (s.getWorld().getNearbyPlayers(s.getLocation(), range).isEmpty()) continue;

            String role = st.actionLeft > 0 ? "action"
                    : (st.moving && c.anims().containsKey("walk") ? "walk" : "ambient");
            Creation.Anim a = c.anims().get(role);
            if (a == null) {
                if (st.showingFrame) { // nothing to play: back to the rest pose
                    s.getEquipment().setHelmet(plugin.createItem(c, 1));
                    st.showingFrame = false;
                    st.role = "";
                }
                continue;
            }
            if (!role.equals(st.role)) {
                st.role = role;
                st.frame = 0;
                st.ticks = a.interval(); // show the first frame right away
            }
            st.ticks += 2;
            if (st.ticks >= a.interval()) {
                st.ticks = 0;
                s.getEquipment().setHelmet(plugin.frameItem(c, a.key(), st.frame));
                st.showingFrame = true;
                st.frame = (st.frame + 1) % a.frames();
                if (role.equals("action")) st.actionLeft--;
            }
        }
    }
}
