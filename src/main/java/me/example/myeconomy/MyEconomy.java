package me.example.myeconomy;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

public class MyEconomy extends JavaPlugin implements Listener, CommandExecutor, TabCompleter {

    private File balancesFile;
    private FileConfiguration balances;
    private final DecimalFormat moneyFormat = new DecimalFormat("#,##0.00");

    @Override
    public void onEnable() {
        if (!getDataFolder().exists() && !getDataFolder().mkdirs()) {
            getLogger().warning("Не удалось создать папку плагина.");
        }

        loadBalances();

        getCommand("money").setExecutor(this);
        getCommand("money").setTabCompleter(this);
        getCommand("pay").setExecutor(this);
        getCommand("pay").setTabCompleter(this);
        getCommand("eco").setExecutor(this);
        getCommand("eco").setTabCompleter(this);

        getServer().getPluginManager().registerEvents(this, this);

        getLogger().info("MyEconomy включен.");
    }

    @Override
    public void onDisable() {
        saveBalances();
        getLogger().info("MyEconomy выключен. Балансы сохранены.");
    }

    private void loadBalances() {
        balancesFile = new File(getDataFolder(), "balances.yml");

        if (!balancesFile.exists()) {
            try {
                if (!balancesFile.createNewFile()) {
                    getLogger().warning("Не удалось создать balances.yml.");
                }
            } catch (IOException e) {
                getLogger().severe("Ошибка создания balances.yml: " + e.getMessage());
            }
        }

        balances = YamlConfiguration.loadConfiguration(balancesFile);
    }

    private void saveBalances() {
        if (balances == null || balancesFile == null) return;

        try {
            balances.save(balancesFile);
        } catch (IOException e) {
            getLogger().severe("Не удалось сохранить balances.yml: " + e.getMessage());
        }
    }

    private String key(UUID uuid) {
        return "players." + uuid.toString() + ".balance";
    }

    public double getBalance(UUID uuid) {
        return balances.getDouble(key(uuid), 0.0D);
    }

    public void setBalance(UUID uuid, double amount) {
        balances.set(key(uuid), round(amount));
        saveBalances();
    }

    public boolean give(UUID uuid, double amount) {
        if (amount < 0) return false;
        setBalance(uuid, getBalance(uuid) + amount);
        return true;
    }

    public boolean take(UUID uuid, double amount) {
        if (amount < 0 || getBalance(uuid) < amount) return false;
        setBalance(uuid, getBalance(uuid) - amount);
        return true;
    }

    private double round(double value) {
        return Math.round(value * 100.0D) / 100.0D;
    }

    private String formatMoney(double amount) {
        return moneyFormat.format(round(amount));
    }

    private boolean validAmount(String text) {
        try {
            double amount = Double.parseDouble(text);
            return Double.isFinite(amount) && amount > 0;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private OfflinePlayer findPlayer(String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) return online;

        for (OfflinePlayer player : Bukkit.getOfflinePlayers()) {
            if (player.getName() != null && player.getName().equalsIgnoreCase(name)) {
                return player;
            }
        }

        return null;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();

        if (!balances.contains(key(uuid))) {
            setBalance(uuid, 0.0D);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        saveBalances();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {

        if (command.getName().equalsIgnoreCase("money")) {
            if (args.length == 0) {
                if (!(sender instanceof Player)) {
                    sender.sendMessage(ChatColor.RED + "Консоль должна указать игрока: /money <игрок>");
                    return true;
                }

                Player player = (Player) sender;
                sender.sendMessage(ChatColor.GREEN + "Ваш баланс: " + ChatColor.GOLD
                        + formatMoney(getBalance(player.getUniqueId())));
                return true;
            }

            if (args.length == 1) {
                OfflinePlayer target = findPlayer(args[0]);

                if (target == null) {
                    sender.sendMessage(ChatColor.RED + "Игрок не найден.");
                    return true;
                }

                sender.sendMessage(ChatColor.YELLOW + "Баланс " + target.getName() + ": "
                        + ChatColor.GOLD + formatMoney(getBalance(target.getUniqueId())));
                return true;
            }

            sender.sendMessage(ChatColor.RED + "Использование: /money [игрок]");
            return true;
        }

        if (command.getName().equalsIgnoreCase("pay")) {
            if (!(sender instanceof Player)) {
                sender.sendMessage(ChatColor.RED + "Команду /pay может использовать только игрок.");
                return true;
            }

            if (args.length != 2) {
                sender.sendMessage(ChatColor.RED + "Использование: /pay <игрок> <сумма>");
                return true;
            }

            Player player = (Player) sender;
            OfflinePlayer target = findPlayer(args[0]);

            if (target == null || !target.hasPlayedBefore() && target.getUniqueId() == null) {
                sender.sendMessage(ChatColor.RED + "Игрок не найден.");
                return true;
            }

            if (target.getUniqueId().equals(player.getUniqueId())) {
                sender.sendMessage(ChatColor.RED + "Нельзя переводить деньги самому себе.");
                return true;
            }

            if (!validAmount(args[1])) {
                sender.sendMessage(ChatColor.RED + "Сумма должна быть положительным числом.");
                return true;
            }

            double amount = round(Double.parseDouble(args[1]));

            if (getBalance(player.getUniqueId()) < amount) {
                sender.sendMessage(ChatColor.RED + "Недостаточно денег.");
                return true;
            }

            take(player.getUniqueId(), amount);
            give(target.getUniqueId(), amount);

            sender.sendMessage(ChatColor.GREEN + "Вы перевели " + ChatColor.GOLD
                    + formatMoney(amount) + ChatColor.GREEN + " игроку " + ChatColor.YELLOW + target.getName() + ".");

            if (target.isOnline()) {
                target.getPlayer().sendMessage(ChatColor.GREEN + "Вы получили " + ChatColor.GOLD
                        + formatMoney(amount) + ChatColor.GREEN + " от " + ChatColor.YELLOW + player.getName() + ".");
            }

            return true;
        }

        if (command.getName().equalsIgnoreCase("eco")) {
            if (!sender.hasPermission("myeconomy.admin")) {
                sender.sendMessage(ChatColor.RED + "У вас нет прав.");
                return true;
            }

            if (args.length < 2) {
                sender.sendMessage(ChatColor.RED + "Использование: /eco <give|take|set|reset> <игрок> [сумма]");
                return true;
            }

            String action = args[0].toLowerCase();
            OfflinePlayer target = findPlayer(args[1]);

            if (target == null) {
                sender.sendMessage(ChatColor.RED + "Игрок не найден.");
                return true;
            }

            UUID uuid = target.getUniqueId();

            switch (action) {
                case "give":
                    if (args.length != 3 || !validAmount(args[2])) {
                        sender.sendMessage(ChatColor.RED + "Использование: /eco give <игрок> <сумма>");
                        return true;
                    }
                    double giveAmount = round(Double.parseDouble(args[2]));
                    give(uuid, giveAmount);
                    sender.sendMessage(ChatColor.GREEN + "Вы выдали " + ChatColor.GOLD
                            + formatMoney(giveAmount) + ChatColor.GREEN + " игроку " + target.getName() + ".");
                    break;

                case "take":
                    if (args.length != 3 || !validAmount(args[2])) {
                        sender.sendMessage(ChatColor.RED + "Использование: /eco take <игрок> <сумма>");
                        return true;
                    }
                    double takeAmount = round(Double.parseDouble(args[2]));
                    if (!take(uuid, takeAmount)) {
                        sender.sendMessage(ChatColor.RED + "У игрока недостаточно денег.");
                        return true;
                    }
                    sender.sendMessage(ChatColor.GREEN + "Вы забрали " + ChatColor.GOLD
                            + formatMoney(takeAmount) + ChatColor.GREEN + " у игрока " + target.getName() + ".");
                    break;

                case "set":
                    if (args.length != 3 || !validAmount(args[2]) && !args[2].equals("0")) {
                        sender.sendMessage(ChatColor.RED + "Использование: /eco set <игрок> <сумма>");
                        return true;
                    }
                    double setAmount = round(Double.parseDouble(args[2]));
                    if (setAmount < 0) {
                        sender.sendMessage(ChatColor.RED + "Баланс не может быть отрицательным.");
                        return true;
                    }
                    setBalance(uuid, setAmount);
                    sender.sendMessage(ChatColor.GREEN + "Баланс " + target.getName() + " установлен на "
                            + ChatColor.GOLD + formatMoney(setAmount) + ".");
                    break;

                case "reset":
                    setBalance(uuid, 0.0D);
                    sender.sendMessage(ChatColor.GREEN + "Баланс " + target.getName() + " сброшен.");
                    break;

                default:
                    sender.sendMessage(ChatColor.RED + "Доступно: give, take, set, reset.");
                    break;
            }

            return true;
        }

        return false;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (command.getName().equalsIgnoreCase("eco")) {
            if (args.length == 1) {
                return filter(Arrays.asList("give", "take", "set", "reset"), args[0]);
            }
            if (args.length == 2) {
                List<String> names = new ArrayList<>();
                for (Player player : Bukkit.getOnlinePlayers()) {
                    names.add(player.getName());
                }
                return filter(names, args[1]);
            }
        }

        if (command.getName().equalsIgnoreCase("pay") && args.length == 1) {
            List<String> names = new ArrayList<>();
            for (Player player : Bukkit.getOnlinePlayers()) {
                names.add(player.getName());
            }
            return filter(names, args[0]);
        }

        if (command.getName().equalsIgnoreCase("money") && args.length == 1) {
            List<String> names = new ArrayList<>();
            for (Player player : Bukkit.getOnlinePlayers()) {
                names.add(player.getName());
            }
            return filter(names, args[0]);
        }

        return Collections.emptyList();
    }

    private List<String> filter(List<String> values, String prefix) {
        List<String> result = new ArrayList<>();
        for (String value : values) {
            if (value.toLowerCase().startsWith(prefix.toLowerCase())) {
                result.add(value);
            }
        }
        return result;
    }
}