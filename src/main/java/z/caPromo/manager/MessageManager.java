package z.caPromo.manager;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import z.caPromo.util.ColorUtils;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class MessageManager {

    private static final String DEFAULT_LANG = "ru_RU";

    private final JavaPlugin plugin;
    private final Logger logger;
    private final File langFolder;
    private String lang;
    private YamlConfiguration yaml;

    public MessageManager(JavaPlugin plugin) {
        this.plugin = plugin;
        this.logger = plugin.getLogger();
        this.langFolder = new File(plugin.getDataFolder(), "lang");
    }

    /**
     * Loads (and, if necessary, reloads) the language file for the given language code.
     * If the requested language does not have a bundled resource and no file exists for it
     * yet, falls back to {@value #DEFAULT_LANG}.
     */
    public void load(String requestedLang) {
        String targetLang = (requestedLang == null || requestedLang.isBlank()) ? DEFAULT_LANG : requestedLang;
        File file = resolveLangFile(targetLang);
        this.lang = file == null ? DEFAULT_LANG : targetLang;
        if (file == null) {
            file = resolveLangFile(DEFAULT_LANG);
        }
        if (file == null) {
            logger.log(Level.SEVERE, "Could not find or create any language file, messages will fall back to keys");
            yaml = new YamlConfiguration();
            return;
        }
        yaml = YamlConfiguration.loadConfiguration(file);
    }

    public void reload() {
        load(lang);
    }

    public String getLang() {
        return lang;
    }

    private File resolveLangFile(String langCode) {
        langFolder.mkdirs();
        File file = new File(langFolder, langCode + ".yml");
        if (file.exists()) {
            return file;
        }
        try (InputStream resource = plugin.getResource("lang/" + langCode + ".yml")) {
            if (resource == null) {
                logger.warning("Language file lang/" + langCode + ".yml was not found, falling back to "
                        + DEFAULT_LANG + ".yml");
                return null;
            }
            YamlConfiguration defaults = YamlConfiguration.loadConfiguration(
                    new InputStreamReader(resource, StandardCharsets.UTF_8));
            defaults.save(file);
            return file;
        } catch (IOException exception) {
            logger.log(Level.SEVERE, "Could not create lang/" + langCode + ".yml", exception);
            return null;
        }
    }

    public String getRaw(String key) {
        return yaml.getString("message." + key, key);
    }

    public String get(String key) {
        String prefix = yaml.getString("success-prefix", "");
        return ColorUtils.colorize(prefix + getRaw(key));
    }

    public String getError(String key) {
        String prefix = yaml.getString("error-prefix", "");
        return ColorUtils.colorize(prefix + getRaw(key));
    }

    public String get(String key, String placeholder, String value) {
        return get(key).replace(placeholder, value);
    }

    public String getError(String key, String placeholder, String value) {
        return getError(key).replace(placeholder, value);
    }
}
