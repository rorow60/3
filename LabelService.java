package dev.customcreations;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * /etiquette : floating text everyone can read. Uses invisible armor stands with a visible custom name,
 * the only floating text that Geyser shows to Bedrock players (text_display entities are Java-only).
 */
public final class LabelService {

    private final CustomCreationsPlugin plugin;
    private final NamespacedKey labelKey;
    private final NamespacedKey textKey;
    private final NamespacedKey ownerKey;

    public LabelService(CustomCreationsPlugin plugin) {
        this.plugin = plugin;
        this.labelKey = CustomCreationsPlugin.key("label");
        this.textKey = CustomCreationsPlugin.key("label_text");
        this.ownerKey = CustomCreationsPlugin.key("label_owner");
    }

    private boolean isLabel(Entity e) {
        return e instanceof ArmorStand && e.getPersistentDataContainer().has(labelKey, PersistentDataType.BYTE);
    }

    private static Component parse(String text) {
        return LegacyComponentSerializer.legacyAmpersand().deserialize(text);
    }

    private boolean canCreate(Player p) {
        return p.hasPermission("customcreations.label") || p.hasPermission("customcreations.admin")
                || plugin.getConfig().getBoolean("labels.allow-all-players", false);
    }

    private boolean canEdit(Player p, ArmorStand s) {
        if (p.hasPermission("customcreations.admin")) return true;
        String owner = s.getPersistentDataContainer().get(ownerKey, PersistentDataType.STRING);
        return owner != null && owner.equals(p.getUniqueId().toString());
    }

    public void handle(Player p, String[] args) {
        if (args.length == 0) {
            p.sendMessage(Gui.text("&e/etiquette <texte> &7: ecrire en l'air ou tu regardes (codes couleur avec &)"));
            p.sendMessage(Gui.text("&e/etiquette modifier <texte> &7: change l'etiquette la plus proche"));
            p.sendMessage(Gui.text("&e/etiquette supprimer &7: supprime l'etiquette la plus proche"));
            p.sendMessage(Gui.text("&e/etiquette liste &7: etiquettes autour de toi"));
            return;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "supprimer", "suppr", "remove" -> remove(p);
            case "liste", "list" -> list(p);
            case "modifier", "edit" -> {
                if (args.length < 2) p.sendMessage(Gui.text("&c/etiquette modifier <texte>"));
                else edit(p, String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length)));
            }
            case "creer", "create" -> {
                if (args.length < 2) p.sendMessage(Gui.text("&c/etiquette creer <texte>"));
                else create(p, String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length)));
            }
            default -> create(p, String.join(" ", args));
        }
    }

    private void create(Player p, String text) {
        if (!canCreate(p)) {
            p.sendMessage(Gui.text("&cTu n'as pas la permission de poser des etiquettes."));
            return;
        }
        int max = plugin.getConfig().getInt("labels.max-length", 120);
        if (text.length() > max) {
            p.sendMessage(Gui.text("&cTexte trop long (" + max + " caracteres maximum)."));
            return;
        }
        if (!p.hasPermission("customcreations.admin")) {
            int limit = plugin.getConfig().getInt("labels.max-per-player", 20);
            long mine = p.getWorld().getEntitiesByClass(ArmorStand.class).stream()
                    .filter(this::isLabel)
                    .filter(s -> p.getUniqueId().toString().equals(
                            s.getPersistentDataContainer().get(ownerKey, PersistentDataType.STRING)))
                    .count();
            if (mine >= limit) {
                p.sendMessage(Gui.text("&cTu as deja " + limit + " etiquettes."));
                return;
            }
        }
        Vector dir = p.getEyeLocation().getDirection();
        RayTraceResult hit = p.rayTraceBlocks(6.0);
        World w = p.getWorld();
        Location at = hit != null && hit.getHitPosition() != null
                ? hit.getHitPosition().toLocation(w).subtract(dir.clone().multiply(0.35))
                : p.getEyeLocation().add(dir.clone().multiply(3.0));
        at.add(0, plugin.getConfig().getDouble("labels.y-offset", -0.4), 0);
        at.setYaw(0);
        at.setPitch(0);
        final String raw = text;
        final UUID owner = p.getUniqueId();
        w.spawn(at, ArmorStand.class, s -> {
            s.setVisible(false);
            s.setGravity(false);
            s.setMarker(true);
            s.setSmall(true);
            s.setBasePlate(false);
            s.setArms(false);
            s.setSilent(true);
            s.setInvulnerable(true);
            s.setPersistent(true);
            s.setCanMove(false);
            s.setCollidable(false);
            s.customName(parse(raw));
            s.setCustomNameVisible(true);
            s.getPersistentDataContainer().set(labelKey, PersistentDataType.BYTE, (byte) 1);
            s.getPersistentDataContainer().set(textKey, PersistentDataType.STRING, raw);
            s.getPersistentDataContainer().set(ownerKey, PersistentDataType.STRING, owner.toString());
        });
        p.sendMessage(Gui.text("&aEtiquette posee. &7(/etiquette supprimer pour l'enlever)"));
    }

    private ArmorStand nearest(Player p, double radius) {
        List<ArmorStand> found = new ArrayList<>();
        for (Entity e : p.getNearbyEntities(radius, radius, radius)) {
            if (isLabel(e)) found.add((ArmorStand) e);
        }
        return found.stream()
                .min(Comparator.comparingDouble(s -> s.getLocation().distanceSquared(p.getLocation())))
                .orElse(null);
    }

    private void remove(Player p) {
        ArmorStand s = nearest(p, 6);
        if (s == null) {
            p.sendMessage(Gui.text("&cAucune etiquette a moins de 6 blocs."));
        } else if (!canEdit(p, s)) {
            p.sendMessage(Gui.text("&cCette etiquette ne t'appartient pas."));
        } else {
            s.remove();
            p.sendMessage(Gui.text("&aEtiquette supprimee."));
        }
    }

    private void edit(Player p, String text) {
        ArmorStand s = nearest(p, 6);
        if (s == null) {
            p.sendMessage(Gui.text("&cAucune etiquette a moins de 6 blocs."));
        } else if (!canEdit(p, s)) {
            p.sendMessage(Gui.text("&cCette etiquette ne t'appartient pas."));
        } else if (text.length() > plugin.getConfig().getInt("labels.max-length", 120)) {
            p.sendMessage(Gui.text("&cTexte trop long."));
        } else {
            s.customName(parse(text));
            s.getPersistentDataContainer().set(textKey, PersistentDataType.STRING, text);
            p.sendMessage(Gui.text("&aEtiquette modifiee."));
        }
    }

    private void list(Player p) {
        List<Entity> near = p.getNearbyEntities(30, 30, 30).stream().filter(this::isLabel)
                .sorted(Comparator.comparingDouble(e -> e.getLocation().distanceSquared(p.getLocation()))).limit(10).toList();
        if (near.isEmpty()) {
            p.sendMessage(Gui.text("&7Aucune etiquette a moins de 30 blocs."));
            return;
        }
        for (Entity e : near) {
            String t = e.getPersistentDataContainer().get(textKey, PersistentDataType.STRING);
            p.sendMessage(Gui.text("&8- &f" + (t == null ? "?" : t) + " &7(" + (int) e.getLocation().distance(p.getLocation()) + " blocs)"));
        }
    }
}
