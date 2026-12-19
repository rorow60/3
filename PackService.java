package dev.customcreations;

import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.UUID;

/**
 * - extracts the bundled packs into plugins/BubulleSMP/pack/
 * - copies the Bedrock pack + Geyser v2 mappings into plugins/Geyser-Spigot/
 * - sends the Java resource pack to every player on join (no command needed)
 */
public final class PackService implements Listener {

    private static final String JAVA_ZIP = "customcreations-java.zip";
    private static final String BEDROCK_PACK = "customcreations-bedrock.mcpack";
    private static final String MAPPINGS = "customcreations_items.json";
    private static final UUID PACK_ID = UUID.nameUUIDFromBytes("customcreations-pack".getBytes(StandardCharsets.UTF_8));

    private final CustomCreationsPlugin plugin;
    private AutoCloseable http;
    private byte[] javaZip;
    private byte[] sha1;
    private String url;

    public PackService(CustomCreationsPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        try {
            File dir = new File(plugin.getDataFolder(), "pack");
            dir.mkdirs();
            javaZip = read("pack/" + JAVA_ZIP);
            byte[] bedrock = read("pack/" + BEDROCK_PACK);
            byte[] mappings = read("pack/" + MAPPINGS);
            Files.write(new File(dir, JAVA_ZIP).toPath(), javaZip);
            Files.write(new File(dir, BEDROCK_PACK).toPath(), bedrock);
            Files.write(new File(dir, MAPPINGS).toPath(), mappings);

            sha1 = MessageDigest.getInstance("SHA-1").digest(javaZip);
            String configured = plugin.getConfig().getString("resource-pack.sha1", "");
            if (configured != null && configured.length() == 40) sha1 = hex(configured);

            if (plugin.getConfig().getBoolean("geyser.export", true)) exportToGeyser(bedrock, mappings);
            setupJavaDelivery();
            plugin.getServer().getPluginManager().registerEvents(this, plugin);
        } catch (Exception ex) {
            plugin.getLogger().severe("Initialisation des packs impossible : " + ex);
        }
    }

    public void stop() {
        HandlerList.unregisterAll(this);
        if (http != null) {
            try {
                http.close();
            } catch (Exception ignored) {
            }
            http = null;
        }
    }

    // ------------------------------------------------------------------ Geyser export

    private void exportToGeyser(byte[] bedrock, byte[] mappings) throws IOException {
        File plugins = plugin.getDataFolder().getParentFile();
        File geyser = new File(plugins, "Geyser-Spigot");
        if (!geyser.isDirectory()) {
            String[] jars = plugins.list((d, n) -> n.toLowerCase().startsWith("geyser") && n.endsWith(".jar"));
            if (jars == null || jars.length == 0) return; // no Geyser on this server
            geyser.mkdirs();
        }
        boolean changed = copyIfDifferent(new File(geyser, "packs/customcreations.mcpack"), bedrock);
        changed |= copyIfDifferent(new File(geyser, "custom_mappings/customcreations_items.json"), mappings);
        if (changed) {
            plugin.getLogger().warning("Pack Bedrock + mappings Geyser mis a jour dans " + geyser.getPath()
                    + " : REDEMARRE le serveur une fois pour que Geyser les charge (enable-custom-content: true).");
        } else {
            plugin.getLogger().info("Fichiers Geyser deja a jour.");
        }
    }

    private boolean copyIfDifferent(File target, byte[] data) throws IOException {
        target.getParentFile().mkdirs();
        if (target.isFile() && Arrays.equals(Files.readAllBytes(target.toPath()), data)) return false;
        Files.write(target.toPath(), data);
        return true;
    }

    // ------------------------------------------------------------------ Java resource pack delivery

    private void setupJavaDelivery() {
        url = null;
        String mode = plugin.getConfig().getString("resource-pack.mode", "auto").toLowerCase();
        if (mode.equals("none")) {
            plugin.getLogger().info("Pack Java non envoye (resource-pack.mode: none).");
            return;
        }
        if (mode.equals("external")) {
            String u = plugin.getConfig().getString("resource-pack.url", "");
            if (u == null || u.isBlank()) {
                plugin.getLogger().warning("resource-pack.mode=external mais resource-pack.url est vide.");
                return;
            }
            url = u;
            plugin.getLogger().info("Pack Java envoye automatiquement depuis " + url);
            return;
        }
        // auto / self-host : the plugin serves the zip itself
        int port = plugin.getConfig().getInt("resource-pack.self-host.port", 0);
        if (port <= 0) port = plugin.getServer().getPort() + 1;
        String host = detectHost();
        if (host == null) {
            plugin.getLogger().warning("Impossible de trouver l'adresse publique : renseigne resource-pack.self-host.public-host.");
            return;
        }
        try {
            http = new PackHttp(port, "/" + JAVA_ZIP, javaZip);
            url = "http://" + host + ":" + port + "/" + JAVA_ZIP;
            plugin.getLogger().info("Pack Java envoye automatiquement aux joueurs depuis " + url);
            plugin.getLogger().info("=> le port TCP " + port + " doit etre ouvert (allocation supplementaire dans ton panel).");
        } catch (Throwable t) {
            plugin.getLogger().warning("Serveur HTTP du pack impossible sur le port " + port + " (" + t + "). "
                    + "Ouvre ce port TCP dans ton panel, change resource-pack.self-host.port, "
                    + "ou heberge le zip et utilise resource-pack.mode: external.");
        }
    }

    private String detectHost() {
        String cfg = plugin.getConfig().getString("resource-pack.self-host.public-host", "");
        if (cfg != null && !cfg.isBlank()) return cfg.trim();
        String ip = plugin.getServer().getIp();
        if (ip != null && !ip.isBlank() && !ip.equals("0.0.0.0")) return ip;
        try {
            HttpURLConnection c = (HttpURLConnection) URI.create("https://api.ipify.org").toURL().openConnection();
            c.setConnectTimeout(3000);
            c.setReadTimeout(3000);
            try (InputStream in = c.getInputStream()) {
                String s = new String(in.readAllBytes(), StandardCharsets.UTF_8).trim();
                return s.isEmpty() ? null : s;
            }
        } catch (Exception ex) {
            return null;
        }
    }

    public boolean sendTo(Player p) {
        if (url == null) return false;
        String prompt = plugin.getConfig().getString("resource-pack.prompt", "");
        p.setResourcePack(PACK_ID, url, sha1,
                prompt == null || prompt.isBlank() ? null : Component.text(prompt),
                plugin.getConfig().getBoolean("resource-pack.force", false));
        return true;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        if (url == null) return;
        // Bedrock players (Geyser) ignore Java packs: they get customcreations.mcpack from Geyser instead.
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> sendTo(e.getPlayer()), 20L);
    }

    // ------------------------------------------------------------------ helpers

    private byte[] read(String resource) throws IOException {
        try (InputStream in = plugin.getResource(resource)) {
            if (in == null) throw new IOException("Ressource manquante : " + resource);
            return in.readAllBytes();
        }
    }

    private static byte[] hex(String s) {
        byte[] out = new byte[s.length() / 2];
        for (int i = 0; i < out.length; i++) {
            out[i] = (byte) Integer.parseInt(s.substring(i * 2, i * 2 + 2), 16);
        }
        return out;
    }
}
