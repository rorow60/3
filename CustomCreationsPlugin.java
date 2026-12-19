package dev.customcreations;

import io.papermc.paper.datacomponent.DataComponentTypes;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

public final class CustomCreationsPlugin extends JavaPlugin {

    /** Namespace used by the resource pack / Geyser mappings (assets/customcreations). */
    public static final String NAMESPACE = "customcreations";

    /**
     * Armor stand placement maths. A head item renders 1:1 at display scale 1.6 and its model
     * centre sits 1.6875 blocks above the stand's feet, so model y=0 is 1.1875 above the feet.
     * Must match STAND_OFFSET in tools/convert.py.
     */
    public static final double STAND_OFFSET = 1.1875;

    private final Map<String, Creation> creations = new LinkedHashMap<>();
    private NamespacedKey itemKey;
    private NamespacedKey standKey;
    private NamespacedKey ownerKey;
    private PetManager pets;
    private PackService packs;
    private RecipeService recipes;
    private EconomyService economy;
    private QuestService quests;
    private ShopService shop;
    private SpawnService spawns;
    private ScoreboardService boards;
    private Prompts prompts;
    private AdminGui admin;
    private AnimationService animations;
    private LabelService labels;
    private static CustomCreationsPlugin instance;

    public static CustomCreationsPlugin get() { return instance; }

    /** Keys keep the fixed "customcreations" namespace (independent of the plugin's name). */
    public static NamespacedKey key(String name) {
        return java.util.Objects.requireNonNull(NamespacedKey.fromString(NAMESPACE + ":" + name));
    }

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();
        getConfig().options().copyDefaults(true); // ajoute les nouvelles options a un ancien config.yml
        saveConfig();
        itemKey = key("item_id");
        standKey = key("creation_id");
        ownerKey = key("owner");

        loadCreations();

        packs = new PackService(this);
        packs.start();

        pets = new PetManager(this);
        pets.start();

        recipes = new RecipeService(this);
        recipes.start();

        economy = new EconomyService(this);
        prompts = new Prompts(this);
        quests = new QuestService(this);
        shop = new ShopService(this);
        spawns = new SpawnService(this);
        boards = new ScoreboardService(this);
        admin = new AdminGui(this);
        boards.start();
        labels = new LabelService(this);
        animations = new AnimationService(this);
        animations.start();
        getServer().getPluginManager().registerEvents(new GuiListener(), this);
        getServer().getPluginManager().registerEvents(prompts, this);
        getServer().getPluginManager().registerEvents(quests, this);
        getServer().getPluginManager().registerEvents(boards, this);
        getServer().getPluginManager().registerEvents(new ToolListener(this), this);

        Commands cmds = new Commands(this);
        for (String n : java.util.List.of("quete", "spawn", "setspawn", "set", "shop", "sell", "ah",
                "balance", "pay", "eco", "opconfig", "etiquette")) {
            org.bukkit.command.PluginCommand pc = getCommand(n);
            if (pc != null) {
                pc.setExecutor(cmds);
                pc.setTabCompleter(cmds);
            }
        }

        getServer().getPluginManager().registerEvents(new CreationListener(this), this);

        CcCommand cmd = new CcCommand(this);
        if (getCommand("cc") != null) {
            getCommand("cc").setExecutor(cmd);
            getCommand("cc").setTabCompleter(cmd);
        }
        getLogger().info(creations.size() + " creations chargees.");
    }

    @Override
    public void onDisable() {
        if (packs != null) packs.stop();
        if (recipes != null) recipes.stop();
    }

    public void reload() {
        reloadConfig();
        packs.stop();
        packs.start();
        recipes.start();
        quests.load();
    }

    private void loadCreations() {
        creations.clear();
        try (InputStream in = getResource("creations.yml")) {
            if (in == null) throw new IllegalStateException("creations.yml manquant dans le jar");
            YamlConfiguration yml = YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
            ConfigurationSection root = yml.getConfigurationSection("creations");
            if (root == null) return;
            for (String id : root.getKeys(false)) {
                ConfigurationSection s = root.getConfigurationSection(id);
                if (s == null) continue;
                Material base = Material.matchMaterial(s.getString("base", "PAPER"));
                Map<String, Creation.Anim> anims = new LinkedHashMap<>();
                ConfigurationSection as = s.getConfigurationSection("animations");
                if (as != null) {
                    for (String role : as.getKeys(false)) {
                        ConfigurationSection r = as.getConfigurationSection(role);
                        if (r == null) continue;
                        anims.put(role, new Creation.Anim(r.getString("key", role), Math.max(1, r.getInt("frames", 1)),
                                Math.max(1, r.getInt("interval", 4))));
                    }
                }
                creations.put(id, new Creation(id, s.getString("name", id),
                        Creation.Kind.parse(s.getString("kind", "furniture")),
                        base == null ? Material.PAPER : base, anims));
            }
        } catch (Exception ex) {
            getLogger().severe("Impossible de charger creations.yml : " + ex.getMessage());
        }
    }

    public Collection<Creation> creations() { return creations.values(); }

    public Creation creation(String id) { return id == null ? null : creations.get(id); }

    public NamespacedKey standKey() { return standKey; }

    public NamespacedKey ownerKey() { return ownerKey; }

    public PetManager pets() { return pets; }

    public PackService packs() { return packs; }

    public RecipeService recipes() { return recipes; }

    public EconomyService economy() { return economy; }

    public QuestService quests() { return quests; }

    public ShopService shop() { return shop; }

    public SpawnService spawns() { return spawns; }

    public Prompts prompts() { return prompts; }

    public AdminGui admin() { return admin; }

    public AnimationService animations() { return animations; }

    public LabelService labels() { return labels; }

    /** Builds the custom item: base material + item_model component (+ PDC tag). */
    public ItemStack createItem(Creation c, int amount) {
        ItemStack item = new ItemStack(c.base(), Math.max(1, amount));
        item.setData(DataComponentTypes.ITEM_MODEL, Key.key(NAMESPACE, c.id()));
        item.setData(DataComponentTypes.ITEM_NAME, Component.text(c.name()));
        // Bedrock cannot stack wearable custom items, keep Java in sync with the Geyser mapping.
        item.setData(DataComponentTypes.MAX_STACK_SIZE, 1);
        item.editMeta(meta -> meta.getPersistentDataContainer().set(itemKey, PersistentDataType.STRING, c.id()));
        return item;
    }

    private final Map<String, ItemStack> frameCache = new java.util.HashMap<>();

    /** The model item for one baked animation frame (worn by the armor stand only). */
    public ItemStack frameItem(Creation c, String animKey, int frame) {
        String model = c.id() + "__" + animKey + "_" + frame;
        return frameCache.computeIfAbsent(model, k -> {
            ItemStack item = createItem(c, 1);
            item.setData(DataComponentTypes.ITEM_MODEL, Key.key(NAMESPACE, k));
            return item;
        }).clone();
    }

    /** Returns the creation an item stack represents, or null. */
    public Creation creationOf(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) return null;
        String id = item.getItemMeta().getPersistentDataContainer().get(itemKey, PersistentDataType.STRING);
        return creation(id);
    }
}
