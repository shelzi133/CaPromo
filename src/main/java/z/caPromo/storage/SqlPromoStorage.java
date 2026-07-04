package z.caPromo.storage;

import org.bukkit.configuration.file.FileConfiguration;
import z.caPromo.model.PromoCode;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class SqlPromoStorage implements PromoStorage {

    private final FileConfiguration config;
    private final Logger logger;
    private Connection connection;

    public SqlPromoStorage(FileConfiguration config, Logger logger) {
        this.config = config;
        this.logger = logger;
    }

    @Override
    public void init() {
        try {
            String host = config.getString("mysql.host", "localhost");
            int port = config.getInt("mysql.port", 3306);
            String database = config.getString("mysql.database", "capromo");
            String user = config.getString("mysql.user", "root");
            String password = config.getString("mysql.password", "");
            boolean useSsl = config.getBoolean("mysql.useSSL", false);
            String url = "jdbc:mysql://" + host + ":" + port + "/" + database
                    + "?useSSL=" + useSsl + "&autoReconnect=true&characterEncoding=UTF-8";
            connection = DriverManager.getConnection(url, user, password);
            try (Statement statement = connection.createStatement()) {
                statement.executeUpdate("CREATE TABLE IF NOT EXISTS promocodes (" +
                        "id VARCHAR(64) PRIMARY KEY," +
                        "usage_limit_user INT," +
                        "usage_limit INT," +
                        "usage_limit_time VARCHAR(32)," +
                        "expire_at BIGINT," +
                        "current_uses INT," +
                        "commands TEXT," +
                        "activate_message TEXT" +
                        ")");
                statement.executeUpdate("CREATE TABLE IF NOT EXISTS promo_usage (" +
                        "code_id VARCHAR(64)," +
                        "player_uuid VARCHAR(64)," +
                        "uses INT," +
                        "PRIMARY KEY(code_id, player_uuid)" +
                        ")");
                statement.executeUpdate("CREATE TABLE IF NOT EXISTS promo_links (" +
                        "code_id VARCHAR(64)," +
                        "param VARCHAR(64)," +
                        "linked_id VARCHAR(64)," +
                        "PRIMARY KEY(code_id, param, linked_id)" +
                        ")");
            }
        } catch (SQLException exception) {
            logger.log(Level.SEVERE, "Could not connect to MySQL database", exception);
        }
    }

    @Override
    public void close() {
        try {
            if (connection != null && !connection.isClosed()) {
                connection.close();
            }
        } catch (SQLException exception) {
            logger.log(Level.SEVERE, "Could not close MySQL connection", exception);
        }
    }

    @Override
    public boolean exists(String id) {
        return get(id) != null;
    }

    @Override
    public PromoCode get(String id) {
        String query = "SELECT * FROM promocodes WHERE id = ?";
        try (PreparedStatement statement = connection.prepareStatement(query)) {
            statement.setString(1, id.toLowerCase());
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    return null;
                }
                return mapResult(result);
            }
        } catch (SQLException exception) {
            logger.log(Level.SEVERE, "Could not fetch promo code", exception);
            return null;
        }
    }

    private PromoCode mapResult(ResultSet result) throws SQLException {
        String id = result.getString("id");
        int usesPerPlayer = result.getInt("usage_limit_user");
        int usageLimit = result.getInt("usage_limit");
        String usageLimitTime = result.getString("usage_limit_time");
        long expireAt = result.getLong("expire_at");
        List<String> commands = deserialize(result.getString("commands"));
        List<String> messages = deserialize(result.getString("activate_message"));
        PromoCode code = new PromoCode(id, usesPerPlayer, usageLimit, usageLimitTime, expireAt, commands, messages);
        code.setCurrentUses(result.getInt("current_uses"));
        loadUsage(code);
        loadLinks(code);
        return code;
    }

    private void loadLinks(PromoCode code) throws SQLException {
        String query = "SELECT param, linked_id FROM promo_links WHERE code_id = ?";
        Map<String, Set<String>> links = new HashMap<>();
        try (PreparedStatement statement = connection.prepareStatement(query)) {
            statement.setString(1, code.getId().toLowerCase());
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    String param = result.getString("param");
                    String linkedId = result.getString("linked_id");
                    links.computeIfAbsent(param, key -> new HashSet<>()).add(linkedId);
                }
            }
        }
        code.setLinks(links);
    }

    private void saveLinks(PromoCode code) {
        String codeId = code.getId().toLowerCase();
        try (PreparedStatement delete = connection.prepareStatement("DELETE FROM promo_links WHERE code_id = ?")) {
            delete.setString(1, codeId);
            delete.executeUpdate();
        } catch (SQLException exception) {
            logger.log(Level.SEVERE, "Could not clear promo code links", exception);
            return;
        }
        for (Map.Entry<String, Set<String>> entry : code.getLinks().entrySet()) {
            for (String linkedId : entry.getValue()) {
                try (PreparedStatement insert = connection.prepareStatement(
                        "REPLACE INTO promo_links (code_id, param, linked_id) VALUES (?,?,?)")) {
                    insert.setString(1, codeId);
                    insert.setString(2, entry.getKey());
                    insert.setString(3, linkedId);
                    insert.executeUpdate();
                } catch (SQLException exception) {
                    logger.log(Level.SEVERE, "Could not save promo code link", exception);
                }
            }
        }
    }

    private void loadUsage(PromoCode code) throws SQLException {
        String query = "SELECT player_uuid, uses FROM promo_usage WHERE code_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(query)) {
            statement.setString(1, code.getId().toLowerCase());
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    try {
                        UUID uuid = UUID.fromString(result.getString("player_uuid"));
                        code.getPlayerUses().put(uuid, result.getInt("uses"));
                    } catch (IllegalArgumentException ignored) {
                    }
                }
            }
        }
    }

    @Override
    public Collection<PromoCode> getAll() {
        List<PromoCode> codes = new ArrayList<>();
        String query = "SELECT * FROM promocodes";
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(query)) {
            while (result.next()) {
                codes.add(mapResult(result));
            }
        } catch (SQLException exception) {
            logger.log(Level.SEVERE, "Could not fetch promo codes", exception);
        }
        return codes;
    }

    @Override
    public void save(PromoCode code) {
        String query = "REPLACE INTO promocodes (id, usage_limit_user, usage_limit, usage_limit_time, " +
                "expire_at, current_uses, commands, activate_message) VALUES (?,?,?,?,?,?,?,?)";
        try (PreparedStatement statement = connection.prepareStatement(query)) {
            statement.setString(1, code.getId().toLowerCase());
            statement.setInt(2, code.getUsesPerPlayer());
            statement.setInt(3, code.getUsageLimit());
            statement.setString(4, code.getUsageLimitTime());
            statement.setLong(5, code.getExpireAt());
            statement.setInt(6, code.getCurrentUses());
            statement.setString(7, serialize(code.getCommands()));
            statement.setString(8, serialize(code.getActivateMessage()));
            statement.executeUpdate();
        } catch (SQLException exception) {
            logger.log(Level.SEVERE, "Could not save promo code", exception);
        }
        saveLinks(code);
    }

    @Override
    public void delete(String id) {
        try (PreparedStatement statement = connection.prepareStatement("DELETE FROM promocodes WHERE id = ?");
             PreparedStatement usage = connection.prepareStatement("DELETE FROM promo_usage WHERE code_id = ?");
             PreparedStatement links = connection.prepareStatement("DELETE FROM promo_links WHERE code_id = ?")) {
            statement.setString(1, id.toLowerCase());
            statement.executeUpdate();
            usage.setString(1, id.toLowerCase());
            usage.executeUpdate();
            links.setString(1, id.toLowerCase());
            links.executeUpdate();
        } catch (SQLException exception) {
            logger.log(Level.SEVERE, "Could not delete promo code", exception);
        }
    }

    @Override
    public void registerUse(String id, UUID uuid) {
        try (PreparedStatement update = connection.prepareStatement(
                "UPDATE promocodes SET current_uses = current_uses + 1 WHERE id = ?")) {
            update.setString(1, id.toLowerCase());
            update.executeUpdate();
        } catch (SQLException exception) {
            logger.log(Level.SEVERE, "Could not update promo code usage", exception);
        }
        int current = getPlayerUses(id, uuid);
        try (PreparedStatement statement = connection.prepareStatement(
                "REPLACE INTO promo_usage (code_id, player_uuid, uses) VALUES (?,?,?)")) {
            statement.setString(1, id.toLowerCase());
            statement.setString(2, uuid.toString());
            statement.setInt(3, current + 1);
            statement.executeUpdate();
        } catch (SQLException exception) {
            logger.log(Level.SEVERE, "Could not save player usage", exception);
        }
    }

    @Override
    public int getPlayerUses(String id, UUID uuid) {
        String query = "SELECT uses FROM promo_usage WHERE code_id = ? AND player_uuid = ?";
        try (PreparedStatement statement = connection.prepareStatement(query)) {
            statement.setString(1, id.toLowerCase());
            statement.setString(2, uuid.toString());
            try (ResultSet result = statement.executeQuery()) {
                if (result.next()) {
                    return result.getInt("uses");
                }
            }
        } catch (SQLException exception) {
            logger.log(Level.SEVERE, "Could not fetch player usage", exception);
        }
        return 0;
    }

    private String serialize(List<String> values) {
        return String.join("\u0001", values);
    }

    private List<String> deserialize(String raw) {
        if (raw == null || raw.isBlank()) {
            return new ArrayList<>();
        }
        return new ArrayList<>(Arrays.asList(raw.split("\u0001")));
    }
}
