package z.caPromo.command;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import z.caPromo.CaPromo;
import z.caPromo.manager.UndoManager;
import z.caPromo.model.PromoCode;
import z.caPromo.util.ColorUtils;
import z.caPromo.util.QuotedArgs;
import z.caPromo.util.TimeUtils;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

public final class CaprCommand implements CommandExecutor, TabCompleter {

    private static final Pattern ID_PATTERN = Pattern.compile("^[A-Za-z0-9]+$");
    private static final List<String> SUBCOMMANDS = Arrays.asList("create", "edit", "remove", "command",
            "list", "info", "top", "link", "unlink", "reset", "undo", "reload");
    private static final List<String> EDIT_FIELDS = Arrays.asList("usage-limit-user", "usage-limit",
            "usage-limit-time", "commands", "activate-message");
    private static final List<String> LINK_FIELDS = Arrays.asList("usage-limit-user", "usage-limit",
            "usage-limit-time");

    private final CaPromo plugin;

    public CaprCommand(CaPromo plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("capr.admin")) {
            sender.sendMessage(ColorUtils.colorize(plugin.getMessageManager().getError("no-permission")));
            return true;
        }
        List<String> tokens = QuotedArgs.parse(label, args);
        if (tokens.isEmpty()) {
            sender.sendMessage(ColorUtils.colorize(plugin.getMessageManager().getError("unknown-subcommand")));
            return true;
        }
        String sub = tokens.get(0).toLowerCase();
        List<String> rest = tokens.subList(1, tokens.size());
        switch (sub) {
            case "create" -> handleCreate(sender, rest);
            case "edit" -> handleEdit(sender, rest);
            case "remove" -> handleRemove(sender, rest);
            case "command" -> handleCommand(sender, rest);
            case "list" -> handleList(sender);
            case "info" -> handleInfo(sender, rest);
            case "top" -> handleTop(sender);
            case "link" -> handleLink(sender, rest);
            case "unlink" -> handleUnlink(sender, rest);
            case "reset" -> handleReset(sender, rest);
            case "undo" -> handleUndo(sender);
            case "reload" -> handleReload(sender);
            default -> sender.sendMessage(ColorUtils.colorize(plugin.getMessageManager().getError("unknown-subcommand")));
        }
        return true;
    }

    private void handleCreate(CommandSender sender, List<String> args) {
        if (args.isEmpty()) {
            sender.sendMessage(plugin.getMessageManager().getError("usage-create"));
            return;
        }
        String id = args.get(0);
        if (!ID_PATTERN.matcher(id).matches()) {
            sender.sendMessage(plugin.getMessageManager().getError("invalid-id"));
            return;
        }
        if (plugin.getPromoManager().get(id) != null) {
            sender.sendMessage(plugin.getMessageManager().getError("code-exists"));
            return;
        }

        boolean usedDefaults;
        int usesPerPlayer;
        int totalUses;
        String expireRaw;
        List<String> commands;
        List<String> messages;

        if (args.size() == 1) {
            usedDefaults = true;
            usesPerPlayer = plugin.getConfig().getInt("defaults.usage-limit-user", 1);
            totalUses = plugin.getConfig().getInt("defaults.usage-limit", -1);
            expireRaw = plugin.getConfig().getString("defaults.usage-limit-time", "-1");
            commands = plugin.getConfig().getStringList("defaults.commands");
            messages = plugin.getConfig().getStringList("defaults.activate-message");
        } else if (args.size() >= 6) {
            usedDefaults = false;
            String usesPerPlayerRaw = args.get(1);
            String totalUsesRaw = args.get(2);
            expireRaw = args.get(3);
            String commandsRaw = args.get(4);
            String messagesRaw = args.get(5);
            try {
                usesPerPlayer = Integer.parseInt(usesPerPlayerRaw);
                totalUses = Integer.parseInt(totalUsesRaw);
            } catch (NumberFormatException exception) {
                sender.sendMessage(plugin.getMessageManager().getError("invalid-number"));
                return;
            }
            commands = QuotedArgs.splitList(commandsRaw, ";");
            messages = QuotedArgs.splitList(messagesRaw, "|");
        } else {
            sender.sendMessage(plugin.getMessageManager().getError("usage-create"));
            return;
        }

        long expireDuration;
        try {
            expireDuration = TimeUtils.parseToMillis(expireRaw);
        } catch (IllegalArgumentException exception) {
            sender.sendMessage(plugin.getMessageManager().getError("invalid-time"));
            return;
        }
        long expireAt = expireDuration < 0 ? -1 : System.currentTimeMillis() + expireDuration;

        PromoCode code = new PromoCode(id, usesPerPlayer, totalUses, expireRaw, expireAt, commands, messages);
        plugin.getPromoManager().create(code);
        plugin.getUndoManager().push("создание промокода " + id,
                () -> plugin.getPromoManager().remove(id));
        if (usedDefaults) {
            sender.sendMessage(plugin.getMessageManager().get("code-created-defaults", "{id}", id));
        } else {
            sender.sendMessage(plugin.getMessageManager().get("code-created", "{id}", id));
        }
    }

    private void handleEdit(CommandSender sender, List<String> args) {
        if (args.size() < 3) {
            sender.sendMessage(plugin.getMessageManager().getError("usage-edit"));
            return;
        }
        String id = args.get(0);
        String field = args.get(1).toLowerCase();
        String value = String.join(" ", args.subList(2, args.size()));

        PromoCode code = plugin.getPromoManager().get(id);
        if (code == null) {
            sender.sendMessage(plugin.getMessageManager().getError("code-not-found"));
            return;
        }
        PromoCode before = code.copy();
        switch (field) {
            case "usage-limit-user" -> {
                try {
                    code.setUsesPerPlayer(Integer.parseInt(value));
                } catch (NumberFormatException exception) {
                    sender.sendMessage(plugin.getMessageManager().getError("invalid-number"));
                    return;
                }
            }
            case "usage-limit" -> {
                try {
                    code.setUsageLimit(Integer.parseInt(value));
                } catch (NumberFormatException exception) {
                    sender.sendMessage(plugin.getMessageManager().getError("invalid-number"));
                    return;
                }
            }
            case "usage-limit-time" -> {
                long millis;
                try {
                    millis = TimeUtils.parseToMillis(value);
                } catch (IllegalArgumentException exception) {
                    sender.sendMessage(plugin.getMessageManager().getError("invalid-time"));
                    return;
                }
                code.setUsageLimitTime(value);
                code.setExpireAt(millis < 0 ? -1 : System.currentTimeMillis() + millis);
            }
            case "commands" -> code.setCommands(QuotedArgs.splitList(value, ";"));
            case "activate-message" -> code.setActivateMessage(QuotedArgs.splitList(value, "|"));
            default -> {
                sender.sendMessage(plugin.getMessageManager().getError("invalid-field"));
                return;
            }
        }
        plugin.getPromoManager().update(code);
        plugin.getUndoManager().push("изменение поля " + field + " промокода " + id, () -> {
            code.restoreFrom(before);
            plugin.getPromoManager().update(code);
        });
        sender.sendMessage(plugin.getMessageManager().get("code-edited", "{field}", field).replace("{id}", id));
    }

    private void handleRemove(CommandSender sender, List<String> args) {
        if (args.isEmpty()) {
            sender.sendMessage(plugin.getMessageManager().getError("usage-remove"));
            return;
        }
        String id = args.get(0);
        PromoCode existing = plugin.getPromoManager().get(id);
        boolean removed = plugin.getPromoManager().remove(id);
        if (removed) {
            if (existing != null) {
                PromoCode snapshot = existing.copy();
                plugin.getUndoManager().push("удаление промокода " + id, () -> {
                    PromoCode restored = new PromoCode(snapshot.getId(), snapshot.getUsesPerPlayer(),
                            snapshot.getUsageLimit(), snapshot.getUsageLimitTime(), snapshot.getExpireAt(),
                            snapshot.getCommands(), snapshot.getActivateMessage());
                    restored.restoreFrom(snapshot);
                    plugin.getPromoManager().create(restored);
                });
            }
            sender.sendMessage(plugin.getMessageManager().get("code-removed", "{id}", id));
        } else {
            sender.sendMessage(plugin.getMessageManager().getError("code-not-found"));
        }
    }

    private void handleCommand(CommandSender sender, List<String> args) {
        if (args.size() < 2) {
            sender.sendMessage(plugin.getMessageManager().getError("usage-command"));
            return;
        }
        String action = args.get(0).toLowerCase();
        String name = args.get(1).toLowerCase();
        if (action.equals("add")) {
            if (plugin.getCommandRegistrar().isRegistered(name)) {
                sender.sendMessage(plugin.getMessageManager().getError("command-exists"));
                return;
            }
            plugin.registerPromoCommand(name);
            plugin.addPromoCommandToConfig(name);
            plugin.getUndoManager().push("регистрация команды /" + name, () -> {
                plugin.getCommandRegistrar().unregister(name);
                plugin.removePromoCommandFromConfig(name);
            });
            sender.sendMessage(plugin.getMessageManager().get("command-added", "{name}", name));
        } else if (action.equals("remove")) {
            if (!plugin.getCommandRegistrar().isRegistered(name)) {
                sender.sendMessage(plugin.getMessageManager().getError("command-not-found"));
                return;
            }
            plugin.getCommandRegistrar().unregister(name);
            plugin.removePromoCommandFromConfig(name);
            plugin.getUndoManager().push("удаление команды /" + name, () -> {
                plugin.registerPromoCommand(name);
                plugin.addPromoCommandToConfig(name);
            });
            sender.sendMessage(plugin.getMessageManager().get("command-removed", "{name}", name));
        } else {
            sender.sendMessage(plugin.getMessageManager().getError("usage-command"));
        }
    }

    private void handleList(CommandSender sender) {
        List<PromoCode> codes = new ArrayList<>(plugin.getPromoManager().getStorage().getAll());
        if (codes.isEmpty()) {
            sender.sendMessage(plugin.getMessageManager().getError("list-empty"));
            return;
        }
        codes.sort(Comparator.comparing(PromoCode::getId, String.CASE_INSENSITIVE_ORDER));
        sender.sendMessage(plugin.getMessageManager().get("list-header", "{count}", String.valueOf(codes.size())));
        for (PromoCode code : codes) {
            sender.sendMessage(plugin.getMessageManager().get("list-entry", "{id}", code.getId())
                    .replace("{uses}", String.valueOf(code.getCurrentUses())));
        }
    }

    private void handleInfo(CommandSender sender, List<String> args) {
        if (args.isEmpty()) {
            sender.sendMessage(plugin.getMessageManager().getError("usage-info"));
            return;
        }
        String id = args.get(0);
        PromoCode code = plugin.getPromoManager().get(id);
        if (code == null) {
            sender.sendMessage(plugin.getMessageManager().getError("code-not-found"));
            return;
        }
        String expire = code.getExpireAt() <= 0
                ? plugin.getMessageManager().getRaw("info-expire-never")
                : new SimpleDateFormat("dd.MM.yyyy HH:mm").format(new Date(code.getExpireAt()));
        String limit = code.getUsageLimit() < 0 ? "∞" : String.valueOf(code.getUsageLimit());
        String limitUser = code.getUsesPerPlayer() < 0 ? "∞" : String.valueOf(code.getUsesPerPlayer());

        sender.sendMessage(plugin.getMessageManager().get("info-header", "{id}", code.getId()));
        sender.sendMessage(plugin.getMessageManager().get("info-uses", "{uses}", String.valueOf(code.getCurrentUses())));
        sender.sendMessage(plugin.getMessageManager().get("info-uses-limit", "{limit}", limit));
        sender.sendMessage(plugin.getMessageManager().get("info-user-limit", "{limit-user}", limitUser));
        sender.sendMessage(plugin.getMessageManager().get("info-expire", "{expire}", expire));
    }

    private void handleTop(CommandSender sender) {
        List<PromoCode> codes = new ArrayList<>(plugin.getPromoManager().getStorage().getAll());
        if (codes.isEmpty()) {
            sender.sendMessage(plugin.getMessageManager().getError("top-empty"));
            return;
        }
        codes.sort(Comparator.comparingInt(PromoCode::getCurrentUses).reversed());
        sender.sendMessage(plugin.getMessageManager().get("top-header"));
        int place = 1;
        for (PromoCode code : codes) {
            sender.sendMessage(plugin.getMessageManager().get("top-entry", "{place}", String.valueOf(place))
                    .replace("{id}", code.getId())
                    .replace("{uses}", String.valueOf(code.getCurrentUses())));
            place++;
        }
    }

    private void handleLink(CommandSender sender, List<String> args) {
        if (args.size() < 3) {
            sender.sendMessage(plugin.getMessageManager().getError("usage-link"));
            return;
        }
        String id1 = args.get(0);
        String id2 = args.get(1);
        String param = args.get(2).toLowerCase();

        if (!LINK_FIELDS.contains(param)) {
            sender.sendMessage(plugin.getMessageManager().getError("invalid-link-field"));
            return;
        }
        if (id1.equalsIgnoreCase(id2)) {
            sender.sendMessage(plugin.getMessageManager().getError("link-same-code"));
            return;
        }
        PromoCode code1 = plugin.getPromoManager().get(id1);
        if (code1 == null) {
            sender.sendMessage(plugin.getMessageManager().getError("code-not-found"));
            return;
        }
        PromoCode code2 = plugin.getPromoManager().get(id2);
        if (code2 == null) {
            sender.sendMessage(plugin.getMessageManager().getError("code-not-found"));
            return;
        }
        Set<String> unionBefore = new HashSet<>();
        unionBefore.addAll(code1.getLinkedIds(param));
        unionBefore.addAll(code2.getLinkedIds(param));
        Map<String, PromoCode> snapshots = new HashMap<>();
        for (String memberId : unionBefore) {
            PromoCode member = plugin.getPromoManager().get(memberId);
            if (member != null) {
                snapshots.put(memberId, member.copy());
            }
        }
        plugin.getPromoManager().link(param, code1, code2);
        plugin.getUndoManager().push("связывание " + id1 + " и " + id2 + " по " + param,
                () -> restoreSnapshots(snapshots));
        sender.sendMessage(plugin.getMessageManager().get("codes-linked", "{id1}", code1.getId())
                .replace("{id2}", code2.getId())
                .replace("{param}", param));
    }

    private void handleUnlink(CommandSender sender, List<String> args) {
        if (args.size() < 2) {
            sender.sendMessage(plugin.getMessageManager().getError("usage-unlink"));
            return;
        }
        String id = args.get(0);
        String param = args.get(1).toLowerCase();

        if (!LINK_FIELDS.contains(param)) {
            sender.sendMessage(plugin.getMessageManager().getError("invalid-link-field"));
            return;
        }
        PromoCode code = plugin.getPromoManager().get(id);
        if (code == null) {
            sender.sendMessage(plugin.getMessageManager().getError("code-not-found"));
            return;
        }
        if (!code.isLinked(param)) {
            sender.sendMessage(plugin.getMessageManager().getError("code-not-linked"));
            return;
        }
        Map<String, PromoCode> snapshots = new HashMap<>();
        for (String memberId : code.getLinkedIds(param)) {
            PromoCode member = plugin.getPromoManager().get(memberId);
            if (member != null) {
                snapshots.put(memberId, member.copy());
            }
        }
        plugin.getPromoManager().unlink(param, code);
        plugin.getUndoManager().push("отвязка " + id + " от группы по " + param,
                () -> restoreSnapshots(snapshots));
        sender.sendMessage(plugin.getMessageManager().get("code-unlinked", "{id}", code.getId())
                .replace("{param}", param));
    }

    private void restoreSnapshots(Map<String, PromoCode> snapshots) {
        for (PromoCode snapshot : snapshots.values()) {
            PromoCode current = plugin.getPromoManager().get(snapshot.getId());
            if (current != null) {
                current.restoreFrom(snapshot);
                plugin.getPromoManager().update(current);
            }
        }
    }

    private void handleReset(CommandSender sender, List<String> args) {
        if (args.size() < 2) {
            sender.sendMessage(plugin.getMessageManager().getError("usage-reset"));
            return;
        }
        String id = args.get(0);
        String param = args.get(1).toLowerCase();
        if (!LINK_FIELDS.contains(param)) {
            sender.sendMessage(plugin.getMessageManager().getError("invalid-reset-field"));
            return;
        }
        PromoCode code = plugin.getPromoManager().get(id);
        if (code == null) {
            sender.sendMessage(plugin.getMessageManager().getError("code-not-found"));
            return;
        }

        String nick = null;
        boolean group = false;
        for (String token : args.subList(2, args.size())) {
            if (token.equalsIgnoreCase("all")) {
                group = true;
            } else {
                nick = token;
            }
        }
        if (nick != null && !param.equals("usage-limit-user")) {
            sender.sendMessage(plugin.getMessageManager().getError("reset-nick-not-applicable"));
            return;
        }

        List<PromoCode> targets = new ArrayList<>();
        if (group) {
            for (String linkedId : code.getLinkedIds(param)) {
                PromoCode member = plugin.getPromoManager().get(linkedId);
                if (member != null) {
                    targets.add(member);
                }
            }
        } else {
            targets.add(code);
        }

        Map<String, PromoCode> snapshots = new HashMap<>();
        for (PromoCode target : targets) {
            snapshots.put(target.getId().toLowerCase(), target.copy());
        }

        switch (param) {
            case "usage-limit-user" -> {
                UUID targetUuid = nick != null ? Bukkit.getOfflinePlayer(nick).getUniqueId() : null;
                for (PromoCode target : targets) {
                    if (targetUuid != null) {
                        target.getPlayerUses().remove(targetUuid);
                    } else {
                        target.getPlayerUses().clear();
                    }
                    plugin.getPromoManager().update(target);
                }
            }
            case "usage-limit" -> {
                for (PromoCode target : targets) {
                    target.setCurrentUses(0);
                    plugin.getPromoManager().update(target);
                }
            }
            case "usage-limit-time" -> {
                boolean anyReset = false;
                for (PromoCode target : targets) {
                    long millis;
                    try {
                        millis = TimeUtils.parseToMillis(target.getUsageLimitTime());
                    } catch (IllegalArgumentException exception) {
                        continue;
                    }
                    if (millis < 0) {
                        continue;
                    }
                    target.setExpireAt(System.currentTimeMillis() + millis);
                    plugin.getPromoManager().update(target);
                    anyReset = true;
                }
                if (!anyReset) {
                    sender.sendMessage(plugin.getMessageManager().getError("reset-no-expiration"));
                    return;
                }
            }
        }

        plugin.getUndoManager().push("сброс " + param + " для " + id,
                () -> restoreSnapshots(snapshots));

        String messageKey;
        if (param.equals("usage-limit-user")) {
            if (nick != null) {
                messageKey = group ? "reset-player-single-group" : "reset-player-single";
            } else {
                messageKey = group ? "reset-player-all-group" : "reset-player-all";
            }
        } else if (param.equals("usage-limit")) {
            messageKey = group ? "reset-usage-limit-group" : "reset-usage-limit";
        } else {
            messageKey = group ? "reset-usage-time-group" : "reset-usage-time";
        }
        sender.sendMessage(plugin.getMessageManager().get(messageKey, "{param}", param)
                .replace("{id}", code.getId())
                .replace("{player}", nick == null ? "" : nick));
    }

    private void handleUndo(CommandSender sender) {
        UndoManager.UndoAction action = plugin.getUndoManager().popLast();
        if (action == null) {
            sender.sendMessage(plugin.getMessageManager().getError("undo-empty"));
            return;
        }
        action.action().run();
        sender.sendMessage(plugin.getMessageManager().get("undo-success", "{action}", action.description()));
    }

    private void handleReload(CommandSender sender) {
        plugin.reloadPlugin();
        sender.sendMessage(plugin.getMessageManager().get("reload-success"));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> results = new ArrayList<>();
        if (!sender.hasPermission("capr.admin")) {
            return results;
        }
        if (args.length == 1) {
            for (String sub : SUBCOMMANDS) {
                if (sub.startsWith(args[0].toLowerCase())) {
                    results.add(sub);
                }
            }
            return results;
        }
        if (args.length == 2) {
            String sub = args[0].toLowerCase();
            if (sub.equals("edit") || sub.equals("remove") || sub.equals("info")
                    || sub.equals("link") || sub.equals("unlink") || sub.equals("reset")) {
                for (PromoCode code : plugin.getPromoManager().getStorage().getAll()) {
                    if (code.getId().toLowerCase().startsWith(args[1].toLowerCase())) {
                        results.add(code.getId());
                    }
                }
            } else if (sub.equals("command")) {
                results.addAll(Arrays.asList("add", "remove"));
            }
            return results;
        }
        if (args.length == 3) {
            String sub = args[0].toLowerCase();
            if (sub.equals("edit")) {
                for (String field : EDIT_FIELDS) {
                    if (field.startsWith(args[2].toLowerCase())) {
                        results.add(field);
                    }
                }
            } else if (sub.equals("link")) {
                for (PromoCode code : plugin.getPromoManager().getStorage().getAll()) {
                    if (!code.getId().equalsIgnoreCase(args[1])
                            && code.getId().toLowerCase().startsWith(args[2].toLowerCase())) {
                        results.add(code.getId());
                    }
                }
            } else if (sub.equals("unlink") || sub.equals("reset")) {
                for (String field : LINK_FIELDS) {
                    if (field.startsWith(args[2].toLowerCase())) {
                        results.add(field);
                    }
                }
            }
            return results;
        }
        if (args.length == 4) {
            String sub = args[0].toLowerCase();
            if (sub.equals("link")) {
                for (String field : LINK_FIELDS) {
                    if (field.startsWith(args[3].toLowerCase())) {
                        results.add(field);
                    }
                }
            } else if (sub.equals("reset")) {
                if ("all".startsWith(args[3].toLowerCase())) {
                    results.add("all");
                }
                for (Player player : Bukkit.getOnlinePlayers()) {
                    if (player.getName().toLowerCase().startsWith(args[3].toLowerCase())) {
                        results.add(player.getName());
                    }
                }
            }
            return results;
        }
        if (args.length == 5 && args[0].equalsIgnoreCase("reset") && "all".startsWith(args[4].toLowerCase())) {
            results.add("all");
        }
        return results;
    }
}
