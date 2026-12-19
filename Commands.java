package dev.customcreations;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** quete, spawn, setspawn, set, shop, sell, ah, balance, pay, eco, opconfig */
public final class Commands implements CommandExecutor, TabCompleter {

    private final CustomCreationsPlugin plugin;

    public Commands(CustomCreationsPlugin plugin) {
        this.plugin = plugin;
    }

    private boolean admin(CommandSender s) {
        if (s.hasPermission("customcreations.admin")) return true;
        s.sendMessage(Gui.text("&cPermission refusee."));
        return false;
    }

    private static double num(String s) {
        try {
            return Double.parseDouble(s.replace(',', '.'));
        } catch (NumberFormatException ex) {
            return -1;
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String name = command.getName().toLowerCase(Locale.ROOT);
        Player p = sender instanceof Player pl ? pl : null;
        boolean needsPlayer = !name.equals("eco");
        if (needsPlayer && p == null) {
            sender.sendMessage("Commande reservee aux joueurs.");
            return true;
        }
        switch (name) {
            case "quete" -> plugin.quests().openGui(p);
            case "spawn" -> {
                plugin.spawns().teleport(p);
                p.sendMessage(Gui.text("&aTeleporte au spawn."));
            }
            case "setspawn" -> setSpawn(p);
            case "set" -> {
                if (args.length >= 1 && args[0].equalsIgnoreCase("spawn")) setSpawn(p);
                else p.sendMessage(Gui.text("&c/set spawn"));
            }
            case "shop" -> plugin.shop().openShop(p, 0);
            case "sell" -> {
                if (args.length >= 1 && args[0].equalsIgnoreCase("hand")) plugin.shop().sellHand(p);
                else plugin.shop().openSell(p);
            }
            case "ah" -> {
                if (args.length >= 2 && args[0].equalsIgnoreCase("sell")) plugin.shop().ahSell(p, num(args[1]));
                else if (args.length >= 1 && args[0].equalsIgnoreCase("sell")) p.sendMessage(Gui.text("&c/ah sell <prix>"));
                else plugin.shop().openAh(p, 0);
            }
            case "balance" -> {
                Player target = args.length >= 1 ? Bukkit.getPlayerExact(args[0]) : p;
                if (target == null) p.sendMessage(Gui.text("&cJoueur introuvable."));
                else p.sendMessage(Gui.text("&6" + target.getName() + " : &e" + plugin.economy().format(plugin.economy().get(target.getUniqueId()))));
            }
            case "pay" -> {
                Player target = args.length >= 1 ? Bukkit.getPlayerExact(args[0]) : null;
                double amount = args.length >= 2 ? num(args[1]) : -1;
                if (target == null || amount <= 0 || target.equals(p)) {
                    p.sendMessage(Gui.text("&c/pay <joueur> <montant>"));
                } else if (!plugin.economy().take(p.getUniqueId(), amount)) {
                    p.sendMessage(Gui.text("&cPas assez d'argent."));
                } else {
                    plugin.economy().add(target.getUniqueId(), amount);
                    p.sendMessage(Gui.text("&aEnvoye " + plugin.economy().format(amount) + " a " + target.getName()));
                    target.sendMessage(Gui.text("&a" + p.getName() + " t'a envoye " + plugin.economy().format(amount)));
                }
            }
            case "eco" -> {
                if (!admin(sender)) return true;
                Player target = args.length >= 2 ? Bukkit.getPlayerExact(args[1]) : null;
                double amount = args.length >= 3 ? num(args[2]) : -1;
                if (target == null || amount < 0) {
                    sender.sendMessage(Gui.text("&c/eco <give|take|set> <joueur> <montant>"));
                    return true;
                }
                switch (args[0].toLowerCase(Locale.ROOT)) {
                    case "give" -> plugin.economy().add(target.getUniqueId(), amount);
                    case "take" -> plugin.economy().set(target.getUniqueId(), plugin.economy().get(target.getUniqueId()) - amount);
                    case "set" -> plugin.economy().set(target.getUniqueId(), amount);
                    default -> {
                        sender.sendMessage(Gui.text("&c/eco <give|take|set> <joueur> <montant>"));
                        return true;
                    }
                }
                sender.sendMessage(Gui.text("&aSolde de " + target.getName() + " : " + plugin.economy().format(plugin.economy().get(target.getUniqueId()))));
            }
            case "etiquette" -> plugin.labels().handle(p, args);
            case "opconfig" -> {
                if (admin(sender)) plugin.admin().openMain(p);
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    private void setSpawn(Player p) {
        if (!admin(p)) return;
        Location l = p.getLocation();
        plugin.spawns().set(l);
        p.getWorld().setSpawnLocation(l);
        p.sendMessage(Gui.text("&aSpawn defini ici."));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        String n = command.getName().toLowerCase(Locale.ROOT);
        if (n.equals("set") && args.length == 1) out.add("spawn");
        if (n.equals("etiquette") && args.length == 1) out.addAll(List.of("creer", "modifier", "supprimer", "liste"));
        if (n.equals("ah") && args.length == 1) out.add("sell");
        if (n.equals("sell") && args.length == 1) out.add("hand");
        if (n.equals("eco") && args.length == 1) out.addAll(List.of("give", "take", "set"));
        if ((n.equals("pay") && args.length == 1) || (n.equals("eco") && args.length == 2) || (n.equals("balance") && args.length == 1)) {
            Bukkit.getOnlinePlayers().forEach(pl -> out.add(pl.getName()));
        }
        return out;
    }
}
