package dev.customcreations;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Sidebar scoreboard, editable in /opconfig. Placeholders: %player% %balance% %online% %quest% %completed% */
public final class ScoreboardService implements Listener {

    private final CustomCreationsPlugin plugin;
    private final Map<UUID, Scoreboard> boards = new HashMap<>();

    public ScoreboardService(CustomCreationsPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::updateAll, 40L, 20L);
    }

    private void updateAll() {
        boolean enabled = plugin.getConfig().getBoolean("scoreboard.enabled", true);
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (enabled) {
                update(p);
            } else if (boards.remove(p.getUniqueId()) != null) {
                p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
            }
        }
    }

    private Component parse(String s, Player p) {
        String t = s.replace("%player%", p.getName())
                .replace("%balance%", plugin.economy().format(plugin.economy().get(p.getUniqueId())))
                .replace("%online%", String.valueOf(Bukkit.getOnlinePlayers().size()))
                .replace("%quest%", plugin.quests().summary(p))
                .replace("%completed%", String.valueOf(plugin.quests().completed(p)));
        return Gui.text(t);
    }

    private void update(Player p) {
        List<String> lines = plugin.getConfig().getStringList("scoreboard.lines");
        Component title = parse(plugin.getConfig().getString("scoreboard.title", "&6&lServeur"), p);
        Scoreboard sb = boards.computeIfAbsent(p.getUniqueId(), k -> Bukkit.getScoreboardManager().getNewScoreboard());
        Objective obj = sb.getObjective("cc");
        if (obj == null) {
            obj = sb.registerNewObjective("cc", Criteria.DUMMY, title);
            obj.setDisplaySlot(DisplaySlot.SIDEBAR);
        }
        obj.displayName(title);
        int n = Math.min(lines.size(), 15);
        for (int i = 0; i < 15; i++) {
            String entry = "\u00a7" + Integer.toHexString(i);
            Team t = sb.getTeam("l" + i);
            if (i < n) {
                if (t == null) {
                    t = sb.registerNewTeam("l" + i);
                    t.addEntry(entry);
                }
                t.prefix(parse(lines.get(i), p));
                obj.getScore(entry).setScore(n - i);
            } else {
                if (t != null) t.unregister();
                sb.resetScores(entry);
            }
        }
        if (p.getScoreboard() != sb) p.setScoreboard(sb);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        boards.remove(e.getPlayer().getUniqueId());
    }
}
