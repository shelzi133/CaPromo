package z.caPromo.util;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandMap;
import org.bukkit.command.SimpleCommandMap;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class CommandRegistrar {

    private final Plugin plugin;
    private final Logger logger;
    private final CommandMap commandMap;
    private final Map<String, Command> knownCommands;
    private final Map<String, Command> registered = new HashMap<>();

    public CommandRegistrar(Plugin plugin) {
        this.plugin = plugin;
        this.logger = plugin.getLogger();
        this.commandMap = resolveCommandMap();
        this.knownCommands = resolveKnownCommands();
    }

    private CommandMap resolveCommandMap() {
        try {
            Field field = Bukkit.getServer().getClass().getDeclaredField("commandMap");
            field.setAccessible(true);
            return (CommandMap) field.get(Bukkit.getServer());
        } catch (ReflectiveOperationException exception) {
            logger.log(Level.SEVERE, "Could not resolve command map", exception);
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Command> resolveKnownCommands() {
        if (!(commandMap instanceof SimpleCommandMap)) {
            return null;
        }
        try {
            Field field = SimpleCommandMap.class.getDeclaredField("knownCommands");
            field.setAccessible(true);
            return (Map<String, Command>) field.get(commandMap);
        } catch (ReflectiveOperationException exception) {
            logger.log(Level.SEVERE, "Could not resolve known commands map", exception);
            return null;
        }
    }

    public void register(String name, Command command) {
        if (commandMap == null) {
            return;
        }
        unregister(name);
        commandMap.register(plugin.getName().toLowerCase(), command);
        registered.put(name.toLowerCase(), command);
    }

    public void unregister(String name) {
        if (commandMap == null) {
            return;
        }
        Command existing = registered.remove(name.toLowerCase());
        if (existing != null) {
            if (knownCommands != null) {
                knownCommands.values().removeIf(cmd -> cmd.equals(existing));
            }
            existing.unregister(commandMap);
        }
    }

    public void unregisterAll() {
        for (String name : registered.keySet().toArray(new String[0])) {
            unregister(name);
        }
    }

    public boolean isRegistered(String name) {
        return registered.containsKey(name.toLowerCase());
    }
}
