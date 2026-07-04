package z.caPromo;

import org.bukkit.plugin.java.JavaPlugin;
import z.caPromo.command.CaprCommand;
import z.caPromo.command.PromoUseCommand;
import z.caPromo.manager.MessageManager;
import z.caPromo.manager.PromoManager;
import z.caPromo.manager.UndoManager;
import z.caPromo.util.CommandRegistrar;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public final class CaPromo extends JavaPlugin {

    private MessageManager messageManager;
    private PromoManager promoManager;
    private CommandRegistrar commandRegistrar;
    private final UndoManager undoManager = new UndoManager();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        File dataFolder = new File(getDataFolder(), "data");
        dataFolder.mkdirs();

        messageManager = new MessageManager(this);
        messageManager.load(getConfig().getString("lang", "ru_RU"));

        promoManager = new PromoManager(dataFolder, getLogger());
        promoManager.init(getConfig());

        commandRegistrar = new CommandRegistrar(this);

        CaprCommand caprCommand = new CaprCommand(this);
        getCommand("capr").setExecutor(caprCommand);
        getCommand("capr").setTabCompleter(caprCommand);

        for (String name : getConfig().getStringList("promo_commands")) {
            registerPromoCommand(name);
        }
    }

    @Override
    public void onDisable() {
        if (promoManager != null) {
            promoManager.shutdown();
        }
        if (commandRegistrar != null) {
            commandRegistrar.unregisterAll();
        }
    }

    public void registerPromoCommand(String name) {
        commandRegistrar.register(name, new PromoUseCommand(this, name));
    }

    public void addPromoCommandToConfig(String name) {
        List<String> commands = new ArrayList<>(getConfig().getStringList("promo_commands"));
        if (!commands.contains(name)) {
            commands.add(name);
        }
        getConfig().set("promo_commands", commands);
        saveConfig();
    }

    public void removePromoCommandFromConfig(String name) {
        List<String> commands = new ArrayList<>(getConfig().getStringList("promo_commands"));
        commands.remove(name);
        getConfig().set("promo_commands", commands);
        saveConfig();
    }

    public void reloadPlugin() {
        reloadConfig();
        messageManager.load(getConfig().getString("lang", "ru_RU"));
        commandRegistrar.unregisterAll();
        promoManager.init(getConfig());
        for (String name : getConfig().getStringList("promo_commands")) {
            registerPromoCommand(name);
        }
    }

    public MessageManager getMessageManager() {
        return messageManager;
    }

    public PromoManager getPromoManager() {
        return promoManager;
    }

    public CommandRegistrar getCommandRegistrar() {
        return commandRegistrar;
    }

    public UndoManager getUndoManager() {
        return undoManager;
    }
}
