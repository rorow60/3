package dev.customcreations;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.TileState;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.GameMode;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.util.RayTraceResult;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/** 3x3 pickaxe/axe/shovel/hoe + multi-catch fishing rod. */
public final class ToolListener implements Listener {

    private static final Material[] EXTRA = {Material.COD, Material.SALMON, Material.PUFFERFISH,
            Material.TROPICAL_FISH, Material.INK_SAC, Material.LILY_PAD, Material.BOWL, Material.STICK,
            Material.STRING, Material.NAME_TAG, Material.SADDLE, Material.NAUTILUS_SHELL};
    private static final int[] WEIGHT = {60, 25, 13, 2, 10, 10, 10, 10, 10, 2, 1, 1};

    private final CustomCreationsPlugin plugin;
    private final Set<UUID> busy = new HashSet<>();
    private final Random random = new Random();

    public ToolListener(CustomCreationsPlugin plugin) {
        this.plugin = plugin;
    }

    // ------------------------------------------------------------------ 3x3 tools

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Player p = e.getPlayer();
        if (busy.contains(p.getUniqueId())) return;
        if (!plugin.getConfig().getBoolean("tools.area-3x3", true)) return;
        if (p.isSneaking()) return; // sneak = one block only
        ItemStack tool = p.getInventory().getItemInMainHand();
        Creation c = plugin.creationOf(tool);
        if (c == null || c.kind() != Creation.Kind.TOOL) return;

        Block origin = e.getBlock();
        BlockFace face = faceOf(p);
        busy.add(p.getUniqueId());
        try {
            for (int a = -1; a <= 1; a++) {
                for (int b = -1; b <= 1; b++) {
                    if (a == 0 && b == 0) continue;
                    int dx = 0, dy = 0, dz = 0;
                    if (face.getModY() != 0) {
                        dx = a;
                        dz = b;
                    } else if (face.getModX() != 0) {
                        dy = a;
                        dz = b;
                    } else {
                        dx = a;
                        dy = b;
                    }
                    Block t = origin.getRelative(dx, dy, dz);
                    if (!breakable(t, tool)) continue;
                    BlockBreakEvent sub = new BlockBreakEvent(t, p); // lets protection plugins veto
                    plugin.getServer().getPluginManager().callEvent(sub);
                    if (sub.isCancelled()) continue;
                    if (p.getGameMode() == GameMode.CREATIVE) {
                        t.setType(Material.AIR);
                    } else {
                        t.breakNaturally(tool);
                        if (!damage(p, tool)) break;
                    }
                }
            }
        } finally {
            busy.remove(p.getUniqueId());
        }
    }

    private boolean breakable(Block t, ItemStack tool) {
        Material m = t.getType();
        if (m.isAir() || t.isLiquid() || m.getHardness() < 0) return false;
        if (!t.isPreferredTool(tool)) return false;
        return !(t.getState() instanceof TileState);
    }

    private BlockFace faceOf(Player p) {
        RayTraceResult r = p.rayTraceBlocks(6.0);
        if (r != null && r.getHitBlockFace() != null) return r.getHitBlockFace();
        float pitch = p.getLocation().getPitch();
        if (pitch > 45) return BlockFace.UP;
        if (pitch < -45) return BlockFace.DOWN;
        return p.getFacing().getOppositeFace();
    }

    /** @return false when the tool broke */
    private boolean damage(Player p, ItemStack tool) {
        ItemMeta meta = tool.getItemMeta();
        if (!(meta instanceof Damageable d) || meta.isUnbreakable()) return true;
        int max = tool.getType().getMaxDurability();
        if (max <= 0) return true;
        d.setDamage(d.getDamage() + 1);
        if (d.getDamage() >= max) {
            p.getInventory().setItemInMainHand(null);
            return false;
        }
        tool.setItemMeta(d);
        return true;
    }

    // ------------------------------------------------------------------ fishing rod

    @EventHandler
    public void onFish(PlayerFishEvent e) {
        if (e.getState() != PlayerFishEvent.State.CAUGHT_FISH) return;
        Player p = e.getPlayer();
        Creation c = plugin.creationOf(p.getInventory().getItemInMainHand());
        if (c == null || c.kind() != Creation.Kind.ROD) c = plugin.creationOf(p.getInventory().getItemInOffHand());
        if (c == null || c.kind() != Creation.Kind.ROD) return;

        int mult = Math.max(1, plugin.getConfig().getInt("rod.multiplier", 3));
        Entity caught = e.getCaught();
        Location loc = caught != null ? caught.getLocation() : e.getHook().getLocation();
        for (int i = 1; i < mult; i++) {
            Item dropped = loc.getWorld().dropItem(loc, randomLoot());
            dropped.setVelocity(p.getLocation().toVector().subtract(loc.toVector()).multiply(0.1).setY(0.3));
        }
    }

    private ItemStack randomLoot() {
        int total = 0;
        for (int w : WEIGHT) total += w;
        int r = random.nextInt(total);
        for (int i = 0; i < EXTRA.length; i++) {
            r -= WEIGHT[i];
            if (r < 0) return new ItemStack(EXTRA[i]);
        }
        return new ItemStack(Material.COD);
    }
}
