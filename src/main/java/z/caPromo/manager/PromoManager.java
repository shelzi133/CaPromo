package z.caPromo.manager;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.configuration.file.FileConfiguration;
import z.caPromo.model.PromoCode;
import z.caPromo.storage.PromoStorage;
import z.caPromo.storage.SqlPromoStorage;
import z.caPromo.storage.YamlPromoStorage;
import z.caPromo.util.ColorUtils;

import java.io.File;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Logger;

public final class PromoManager {

    private final File dataFolder;
    private final Logger logger;
    private PromoStorage storage;

    public PromoManager(File dataFolder, Logger logger) {
        this.dataFolder = dataFolder;
        this.logger = logger;
    }

    public void init(FileConfiguration config) {
        if (storage != null) {
            storage.close();
        }
        String type = config.getString("data-type", "yml");
        if (type.equalsIgnoreCase("sql")) {
            storage = new SqlPromoStorage(config, logger);
        } else {
            storage = new YamlPromoStorage(dataFolder, logger);
        }
        storage.init();
    }

    public void shutdown() {
        if (storage != null) {
            storage.close();
        }
    }

    public PromoStorage getStorage() {
        return storage;
    }

    public boolean create(PromoCode code) {
        if (storage.exists(code.getId())) {
            return false;
        }
        storage.save(code);
        return true;
    }

    public void update(PromoCode code) {
        storage.save(code);
    }

    public boolean remove(String id) {
        if (!storage.exists(id)) {
            return false;
        }
        storage.delete(id);
        return true;
    }

    public PromoCode get(String id) {
        return storage.get(id);
    }

    public boolean link(String param, PromoCode codeA, PromoCode codeB) {
        Set<String> group = new HashSet<>();
        group.addAll(codeA.getLinkedIds(param));
        group.addAll(codeB.getLinkedIds(param));
        boolean anyUpdated = false;
        for (String memberId : group) {
            PromoCode member = storage.get(memberId);
            if (member == null) {
                continue;
            }
            member.setLinkedIds(param, group);
            storage.save(member);
            anyUpdated = true;
        }
        return anyUpdated;
    }

    public void unlink(String param, PromoCode code) {
        Set<String> group = code.getLinkedIds(param);
        for (String memberId : group) {
            if (memberId.equalsIgnoreCase(code.getId())) {
                continue;
            }
            PromoCode member = storage.get(memberId);
            if (member == null) {
                continue;
            }
            Set<String> remaining = new HashSet<>(member.getLinkedIds(param));
            remaining.remove(code.getId().toLowerCase());
            member.setLinkedIds(param, remaining);
            storage.save(member);
        }
        code.removeLink(param);
        storage.save(code);
    }

    public enum UseResult {
        SUCCESS, NOT_FOUND, EXPIRED, LIMIT_REACHED, USER_LIMIT_REACHED
    }

    public UseResult use(Player player, String id) {
        PromoCode code = storage.get(id);
        if (code == null) {
            return UseResult.NOT_FOUND;
        }
        if (isExpiredWithLinks(code)) {
            return UseResult.EXPIRED;
        }
        if (isUsageLimitReachedWithLinks(code)) {
            return UseResult.LIMIT_REACHED;
        }
        if (isPlayerLimitReachedWithLinks(code, player.getUniqueId())) {
            return UseResult.USER_LIMIT_REACHED;
        }
        for (String command : code.getCommands()) {
            String parsed = command.replace("{player}", player.getName());
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), parsed);
        }
        for (String line : code.getActivateMessage()) {
            player.sendMessage(ColorUtils.colorize(line.replace("{player}", player.getName())
                    .replace("{id}", code.getId())));
        }
        storage.registerUse(id, player.getUniqueId());
        return UseResult.SUCCESS;
    }

    private boolean isExpiredWithLinks(PromoCode code) {
        if (code.isExpired()) {
            return true;
        }
        if (!code.isLinked("usage-limit-time")) {
            return false;
        }
        for (String linkedId : code.getLinkedIds("usage-limit-time")) {
            PromoCode other = storage.get(linkedId);
            if (other != null && other.isExpired()) {
                return true;
            }
        }
        return false;
    }

    private boolean isUsageLimitReachedWithLinks(PromoCode code) {
        if (code.getUsageLimit() < 0) {
            return false;
        }
        if (!code.isLinked("usage-limit")) {
            return code.isUsageLimitReached();
        }
        int total = 0;
        for (String linkedId : code.getLinkedIds("usage-limit")) {
            PromoCode other = storage.get(linkedId);
            if (other != null) {
                total += other.getCurrentUses();
            }
        }
        return total >= code.getUsageLimit();
    }

    private boolean isPlayerLimitReachedWithLinks(PromoCode code, UUID uuid) {
        if (code.getUsesPerPlayer() < 0) {
            return false;
        }
        if (!code.isLinked("usage-limit-user")) {
            return code.isPlayerLimitReached(uuid);
        }
        int total = 0;
        for (String linkedId : code.getLinkedIds("usage-limit-user")) {
            PromoCode other = storage.get(linkedId);
            if (other != null) {
                total += other.getUsesByPlayer(uuid);
            }
        }
        return total >= code.getUsesPerPlayer();
    }
}
