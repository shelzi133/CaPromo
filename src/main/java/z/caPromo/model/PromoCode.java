package z.caPromo.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class PromoCode {

    private String id;
    private int usesPerPlayer;
    private int usageLimit;
    private String usageLimitTime;
    private long expireAt;
    private List<String> commands;
    private List<String> activateMessage;
    private int currentUses;
    private final Map<UUID, Integer> playerUses;
    private final Map<String, Set<String>> links;

    public PromoCode(String id, int usesPerPlayer, int usageLimit, String usageLimitTime,
                      long expireAt, List<String> commands, List<String> activateMessage) {
        this.id = id;
        this.usesPerPlayer = usesPerPlayer;
        this.usageLimit = usageLimit;
        this.usageLimitTime = usageLimitTime;
        this.expireAt = expireAt;
        this.commands = new ArrayList<>(commands);
        this.activateMessage = new ArrayList<>(activateMessage);
        this.currentUses = 0;
        this.playerUses = new HashMap<>();
        this.links = new HashMap<>();
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public int getUsesPerPlayer() {
        return usesPerPlayer;
    }

    public void setUsesPerPlayer(int usesPerPlayer) {
        this.usesPerPlayer = usesPerPlayer;
    }

    public int getUsageLimit() {
        return usageLimit;
    }

    public void setUsageLimit(int usageLimit) {
        this.usageLimit = usageLimit;
    }

    public String getUsageLimitTime() {
        return usageLimitTime;
    }

    public void setUsageLimitTime(String usageLimitTime) {
        this.usageLimitTime = usageLimitTime;
    }

    public long getExpireAt() {
        return expireAt;
    }

    public void setExpireAt(long expireAt) {
        this.expireAt = expireAt;
    }

    public List<String> getCommands() {
        return commands;
    }

    public void setCommands(List<String> commands) {
        this.commands = commands;
    }

    public List<String> getActivateMessage() {
        return activateMessage;
    }

    public void setActivateMessage(List<String> activateMessage) {
        this.activateMessage = activateMessage;
    }

    public int getCurrentUses() {
        return currentUses;
    }

    public void setCurrentUses(int currentUses) {
        this.currentUses = currentUses;
    }

    public void incrementCurrentUses() {
        this.currentUses++;
    }

    public Map<UUID, Integer> getPlayerUses() {
        return playerUses;
    }

    public int getUsesByPlayer(UUID uuid) {
        return playerUses.getOrDefault(uuid, 0);
    }

    public void addPlayerUse(UUID uuid) {
        playerUses.merge(uuid, 1, Integer::sum);
    }

    public boolean isExpired() {
        return expireAt > 0 && System.currentTimeMillis() > expireAt;
    }

    public boolean isUsageLimitReached() {
        return usageLimit > 0 && currentUses >= usageLimit;
    }

    public boolean isPlayerLimitReached(UUID uuid) {
        return usesPerPlayer > 0 && getUsesByPlayer(uuid) >= usesPerPlayer;
    }

    /**
     * Raw links map: parameter name (e.g. "usage-limit-user") -> lowercase ids of every
     * promo code that shares that limit with this one (not including this code itself).
     */
    public Map<String, Set<String>> getLinks() {
        return links;
    }

    public void setLinks(Map<String, Set<String>> newLinks) {
        links.clear();
        for (Map.Entry<String, Set<String>> entry : newLinks.entrySet()) {
            Set<String> normalized = new HashSet<>();
            for (String value : entry.getValue()) {
                normalized.add(value.toLowerCase());
            }
            links.put(entry.getKey().toLowerCase(), normalized);
        }
    }

    /**
     * Returns the full link group for the given parameter, always including this code's own id.
     */
    public Set<String> getLinkedIds(String param) {
        Set<String> group = links.get(param.toLowerCase());
        Set<String> result = new HashSet<>();
        if (group != null) {
            result.addAll(group);
        }
        result.add(id.toLowerCase());
        return result;
    }

    public void setLinkedIds(String param, Set<String> ids) {
        Set<String> normalized = new HashSet<>();
        for (String value : ids) {
            if (!value.equalsIgnoreCase(id)) {
                normalized.add(value.toLowerCase());
            }
        }
        if (normalized.isEmpty()) {
            links.remove(param.toLowerCase());
        } else {
            links.put(param.toLowerCase(), normalized);
        }
    }

    public void removeLink(String param) {
        links.remove(param.toLowerCase());
    }

    public boolean isLinked(String param) {
        Set<String> group = links.get(param.toLowerCase());
        return group != null && !group.isEmpty();
    }

    /**
     * Creates a deep copy of this promo code's mutable state, used to snapshot state
     * before a mutation so it can be restored later (e.g. by /capr undo or /capr reset).
     */
    public PromoCode copy() {
        PromoCode copy = new PromoCode(id, usesPerPlayer, usageLimit, usageLimitTime, expireAt,
                new ArrayList<>(commands), new ArrayList<>(activateMessage));
        copy.currentUses = this.currentUses;
        copy.playerUses.putAll(this.playerUses);
        for (Map.Entry<String, Set<String>> entry : this.links.entrySet()) {
            copy.links.put(entry.getKey(), new HashSet<>(entry.getValue()));
        }
        return copy;
    }

    /**
     * Restores this promo code's mutable state from a previously taken snapshot.
     */
    public void restoreFrom(PromoCode snapshot) {
        this.usesPerPlayer = snapshot.usesPerPlayer;
        this.usageLimit = snapshot.usageLimit;
        this.usageLimitTime = snapshot.usageLimitTime;
        this.expireAt = snapshot.expireAt;
        this.commands = new ArrayList<>(snapshot.commands);
        this.activateMessage = new ArrayList<>(snapshot.activateMessage);
        this.currentUses = snapshot.currentUses;
        this.playerUses.clear();
        this.playerUses.putAll(snapshot.playerUses);
        this.links.clear();
        for (Map.Entry<String, Set<String>> entry : snapshot.links.entrySet()) {
            this.links.put(entry.getKey(), new HashSet<>(entry.getValue()));
        }
    }
}
