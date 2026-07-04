package z.caPromo.command;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import z.caPromo.CaPromo;
import z.caPromo.manager.PromoManager;
import z.caPromo.model.PromoCode;
import z.caPromo.util.ColorUtils;

import java.util.ArrayList;
import java.util.List;

public final class PromoUseCommand extends Command {

    private final CaPromo plugin;

    public PromoUseCommand(CaPromo plugin, String name) {
        super(name);
        this.plugin = plugin;
        this.setDescription("Activate a promo code");
        this.setUsage("/" + name + " <code>");
        this.setPermission("capr.use");
    }

    @Override
    public boolean execute(CommandSender sender, String commandLabel, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(ColorUtils.colorize(plugin.getMessageManager().getError("player-only")));
            return true;
        }
        if (!sender.hasPermission("capr.use")) {
            sender.sendMessage(ColorUtils.colorize(plugin.getMessageManager().getError("no-permission")));
            return true;
        }
        if (args.length < 1) {
            sender.sendMessage(ColorUtils.colorize(plugin.getMessageManager().getError("usage-use")));
            return true;
        }
        String id = args[0];
        PromoManager.UseResult result = plugin.getPromoManager().use(player, id);
        switch (result) {
            case SUCCESS -> sender.sendMessage(plugin.getMessageManager().get("code-activated", "{id}", id));
            case NOT_FOUND -> sender.sendMessage(plugin.getMessageManager().getError("code-not-found"));
            case EXPIRED -> sender.sendMessage(plugin.getMessageManager().getError("code-expired"));
            case LIMIT_REACHED -> sender.sendMessage(plugin.getMessageManager().getError("code-limit-reached"));
            case USER_LIMIT_REACHED -> sender.sendMessage(plugin.getMessageManager().getError("code-user-limit-reached"));
        }
        return true;
    }

    @Override
    public boolean testPermissionSilent(org.bukkit.command.CommandSender target) {
        if (!plugin.getConfig().getBoolean("tabcompleter.command", true)) {
            return false;
        }
        return super.testPermissionSilent(target);
    }

    @Override
    public List<String> tabComplete(CommandSender sender, String alias, String[] args) {
        boolean commandTab = plugin.getConfig().getBoolean("tabcompleter.command", true);
        if (!commandTab) {
            return new ArrayList<>();
        }
        boolean codeTab = plugin.getConfig().getBoolean("tabcompleter.code", true);
        if (!codeTab || args.length != 1) {
            return new ArrayList<>();
        }
        List<String> options = new ArrayList<>();
        String prefix = args[0].toLowerCase();
        for (PromoCode code : plugin.getPromoManager().getStorage().getAll()) {
            if (code.isExpired() || code.isUsageLimitReached()) {
                continue;
            }
            if (code.getId().toLowerCase().startsWith(prefix)) {
                options.add(code.getId());
            }
        }
        return options;
    }
}
