package z.caPromo.storage;

import org.bukkit.configuration.file.YamlConfiguration;
import z.caPromo.model.PromoCode;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class YamlPromoStorage implements PromoStorage {

    private final File file;
    private final Logger logger;
    private final Map<String, PromoCode> cache = new ConcurrentHashMap<>();
    private YamlConfiguration yaml;

    public YamlPromoStorage(File dataFolder, Logger logger) {
        this.file = new File(dataFolder, "promo.yml");
        this.logger = logger;
    }

    @Override
    public void init() {
        if (!file.exists()) {
            try {
                file.getParentFile().mkdirs();
                file.createNewFile();
            } catch (IOException exception) {
                logger.log(Level.SEVERE, "Could not create promo.yml", exception);
            }
        }
        yaml = YamlConfiguration.loadConfiguration(file);
        cache.clear();
        if (yaml.isConfigurationSection("promocodes")) {
            for (String id : yaml.getConfigurationSection("promocodes").getKeys(false)) {
                String path = "promocodes." + id + ".";
                int usesPerPlayer = yaml.getInt(path + "usage-limit-user", -1);
                int usageLimit = yaml.getInt(path + "usage-limit", -1);
                String usageLimitTime = yaml.getString(path + "usage-limit-time", "-1");
                long expireAt = yaml.getLong(path + "expire-at", -1);
                List<String> commands = yaml.getStringList(path + "commands");
                List<String> messages = yaml.getStringList(path + "activate-message");
                PromoCode code = new PromoCode(id, usesPerPlayer, usageLimit, usageLimitTime, expireAt,
                        commands, messages);
                code.setCurrentUses(yaml.getInt(path + "current-uses", 0));
                if (yaml.isConfigurationSection(path + "player-uses")) {
                    for (String uuidString : yaml.getConfigurationSection(path + "player-uses").getKeys(false)) {
                        try {
                            UUID uuid = UUID.fromString(uuidString);
                            int uses = yaml.getInt(path + "player-uses." + uuidString);
                            code.getPlayerUses().put(uuid, uses);
                        } catch (IllegalArgumentException ignored) {
                        }
                    }
                }
                if (yaml.isConfigurationSection(path + "links")) {
                    Map<String, Set<String>> loadedLinks = new HashMap<>();
                    for (String param : yaml.getConfigurationSection(path + "links").getKeys(false)) {
                        List<String> linkedIds = yaml.getStringList(path + "links." + param);
                        loadedLinks.put(param, new HashSet<>(linkedIds));
                    }
                    code.setLinks(loadedLinks);
                }
                cache.put(id.toLowerCase(), code);
            }
        }
    }

    @Override
    public void close() {
        // Intentionally no flush here: every mutation (save/delete/registerUse)
        // already flushes to disk immediately. Flushing again on close would
        // overwrite promo.yml with the old in-memory cache, wiping out any
        // manual edits made to the file before a reload re-reads it.
        cache.clear();
    }

    private void flush() {
        try {
            yaml.set("promocodes", null);
            for (PromoCode code : cache.values()) {
                String path = "promocodes." + code.getId() + ".";
                yaml.set(path + "usage-limit-user", code.getUsesPerPlayer());
                yaml.set(path + "usage-limit", code.getUsageLimit());
                yaml.set(path + "usage-limit-time", code.getUsageLimitTime());
                yaml.set(path + "expire-at", code.getExpireAt());
                yaml.set(path + "commands", code.getCommands());
                yaml.set(path + "activate-message", code.getActivateMessage());
                yaml.set(path + "current-uses", code.getCurrentUses());
                for (Map.Entry<UUID, Integer> entry : code.getPlayerUses().entrySet()) {
                    yaml.set(path + "player-uses." + entry.getKey(), entry.getValue());
                }
                for (Map.Entry<String, Set<String>> entry : code.getLinks().entrySet()) {
                    if (!entry.getValue().isEmpty()) {
                        yaml.set(path + "links." + entry.getKey(), new ArrayList<>(entry.getValue()));
                    }
                }
            }
            yaml.save(file);
        } catch (IOException exception) {
            logger.log(Level.SEVERE, "Could not save promo.yml", exception);
        }
    }

    @Override
    public boolean exists(String id) {
        return cache.containsKey(id.toLowerCase());
    }

    @Override
    public PromoCode get(String id) {
        return cache.get(id.toLowerCase());
    }

    @Override
    public Collection<PromoCode> getAll() {
        return new ArrayList<>(cache.values());
    }

    @Override
    public void save(PromoCode code) {
        cache.put(code.getId().toLowerCase(), code);
        flush();
    }

    @Override
    public void delete(String id) {
        cache.remove(id.toLowerCase());
        flush();
    }

    @Override
    public void registerUse(String id, UUID uuid) {
        PromoCode code = get(id);
        if (code == null) {
            return;
        }
        code.incrementCurrentUses();
        code.addPlayerUse(uuid);
        flush();
    }

    @Override
    public int getPlayerUses(String id, UUID uuid) {
        PromoCode code = get(id);
        if (code == null) {
            return 0;
        }
        return code.getUsesByPlayer(uuid);
    }

    public Map<String, PromoCode> getCache() {
        return new HashMap<>(cache);
    }
}
