package santexfr;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.jetbrains.annotations.NotNull;
import santexfr.api.ClientDetectorAPI;
import santexfr.events.PlayerClientChangeEvent;
import santexfr.events.PlayerClientDetectEvent;
import santexfr.utils.DiscordWebhook;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@SuppressWarnings({"unused","UnusedReturnValue"})
public class DetectorManager implements Listener{
    private static final @NotNull ConcurrentHashMap<@NotNull String,@NotNull Set<@NotNull Player>> clientCache = new ConcurrentHashMap<>();
    private static final @NotNull ConcurrentHashMap<UUID, String> playerToBrand = new ConcurrentHashMap<>();

    public static @NotNull ConcurrentHashMap<@NotNull String,@NotNull Set<@NotNull Player>> getClientCache(){
        return clientCache;
    }

    public static String getBrandOf(Player p) {
        return playerToBrand.get(p.getUniqueId());
    }

    public static void updateBrand(Player p, String newBrand) {
        UUID uuid = p.getUniqueId();
        String old = playerToBrand.get(uuid);

        if (old != null) {
            Set<Player> players = clientCache.get(old);
            if (players != null) players.remove(p);
        }

        playerToBrand.put(uuid, newBrand);
        clientCache.computeIfAbsent(newBrand, k -> ConcurrentHashMap.newKeySet()).add(p);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        final ClientDetectorExtra instance = ClientDetectorExtra.getInstance();
        final Player p = e.getPlayer();
        ClientDetectorExtra.getServerImplementation().entity(p).runDelayed(() -> Updater.notify(p), 40L);

        ClientDetectorExtra.getServerImplementation().entity(p).runDelayed(() -> {
            if (!p.isOnline()) return;

            final String pName = p.getName();
            final ClientDetectorAPI api = ClientDetectorExtra.getApi();
            final String brand = api.getClientBrand(p);
            final boolean bedrock = api.isBedrock(p);

            updateBrand(p, brand);

            ClientDetectorExtra.getServerImplementation().global().execute(() ->
                    Bukkit.getPluginManager().callEvent(new PlayerClientDetectEvent(p, brand, bedrock)));

            checkBrand(instance, p, brand);

            ClientDetectorExtra.getServerImplementation().async().runNow(() -> {
                final String message = instance.getRawMessage("player-info")
                        .replace("%player%", pName)
                        .replace("%brand%", brand)
                        .replace("%is_bedrock%", instance.yesNo(bedrock));
                instance.broadcastAdmins(instance.getPrefix() + message);

                handleJoinWebhook(instance, pName, brand, bedrock);

                final santexfr.internal.HistoryManager history = instance.getHistoryManager();
                if (history != null) {
                    final String previous = history.record(p.getUniqueId(), pName, brand, bedrock);
                    if (previous != null && !previous.equals(brand)) {
                        onClientChange(instance, p, previous, brand, false);
                    }
                }
            });
        }, 3L);
    }

    /**
     * Appelé à chaque changement de client : lance l'événement, et si activé, alerte le staff et Discord.
     * @param inGame true si le changement a lieu en pleine partie, false s'il date de la dernière connexion
     */
    public static void onClientChange(ClientDetectorExtra instance, Player p, String oldBrand, String newBrand, boolean inGame) {
        ClientDetectorExtra.getServerImplementation().global().execute(() ->
                Bukkit.getPluginManager().callEvent(new PlayerClientChangeEvent(p, oldBrand, newBrand, inGame)));

        if (!inGame && !instance.getConfig().getBoolean("history.alert-on-change", true)) return;

        final String name = p.getName();
        instance.broadcastAdmins(instance.getPrefix() + instance.getRawMessage(inGame ? "alert-ingame-change" : "alert-login-change")
                .replace("%player%", name).replace("%old%", oldBrand).replace("%new%", newBrand));

        if (!instance.isWebhookEnabled() || !instance.isWebhookAlertChange()) return;
        if (instance.isWebhookEmbed()) {
            final Map<String, String> fields = new LinkedHashMap<>();
            fields.put(instance.getRawMessage("webhook-field-player"), name);
            fields.put(instance.getRawMessage("webhook-field-old"), oldBrand);
            fields.put(instance.getRawMessage("webhook-field-new"), newBrand);
            DiscordWebhook.sendEmbed(instance.getWebhookUrl(), instance.getRawMessage("webhook-embed-change-title").replace("%player%", name),
                    instance.getEmbedColor("change", 0xFFAA00), name, fields);
        } else {
            DiscordWebhook.send(instance.getWebhookUrl(), instance.getRawMessage("webhook-change")
                    .replace("%player%", name).replace("%old%", oldBrand).replace("%new%", newBrand));
        }
    }

    private static boolean matchesAny(@NotNull String value, @NotNull List<String> keywords) {
        final String lower = value.toLowerCase();
        for (String keyword : keywords) {
            if (!keyword.isEmpty() && lower.contains(keyword.toLowerCase())) return true;
        }
        return false;
    }

    /** Blacklist/whitelist des clients. */
    private void checkBrand(ClientDetectorExtra instance, Player p, String brand) {
        if (!instance.getConfig().getBoolean("blacklist.enabled", false)) return;
        if (p.hasPermission("clientdetector.bypass.blacklist")) return;

        final boolean whitelist = instance.getConfig().getString("blacklist.mode", "blacklist").equalsIgnoreCase("whitelist");
        final boolean restricted = whitelist
                ? !matchesAny(brand, instance.getConfig().getStringList("blacklist.allowed-brands"))
                : matchesAny(brand, instance.getConfig().getStringList("blacklist.restricted-brands"));

        if (restricted) executeActions(instance, p, brand, whitelist ? "alert-whitelist" : "alert-blacklist");
    }

    /** Blacklist des mods, appelée par ModChannelListener une fois les mods détectés. */
    public static void checkMods(ClientDetectorExtra instance, Player p, List<String> mods) {
        if (!instance.getConfig().getBoolean("blacklist.enabled", false)) return;
        if (p.hasPermission("clientdetector.bypass.blacklist")) return;

        final List<String> forbidden = instance.getConfig().getStringList("blacklist.restricted-mods");
        final List<String> found = new ArrayList<>();
        for (String mod : mods) {
            if (matchesAny(mod, forbidden)) found.add(mod);
        }
        if (!found.isEmpty()) executeActions(instance, p, String.join(", ", found), "alert-blacklist-mod");
    }

    private static void executeActions(ClientDetectorExtra instance, Player p, String detail, String alertKey) {
        for (String action : instance.getConfig().getStringList("blacklist.actions")) {
            String[] parts = action.split(":", 2);
            String type = parts[0].trim().toUpperCase();
            String value = parts.length > 1 ? parts[1].replace("%player%", p.getName()).replace("%brand%", detail) : "";

            switch (type) {
                case "KICK" -> ClientDetectorExtra.getServerImplementation().entity(p).run(() -> p.kick(value.isEmpty()
                        ? net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.legacySection().deserialize(instance.getRawMessage("blacklist-default-kick"))
                        : net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().deserialize(value)));
                case "BAN" -> ClientDetectorExtra.getServerImplementation().global().run(() ->
                        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "ban " + p.getName() + " " + value));
                case "COMMAND" -> ClientDetectorExtra.getServerImplementation().global().run(() ->
                        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), value));
                case "NOTIFY" -> {
                    instance.broadcastAdmins(instance.getPrefix() + instance.getRawMessage(alertKey)
                            .replace("%player%", p.getName()).replace("%brand%", detail));
                    if (instance.isWebhookEnabled() && instance.getConfig().getBoolean("webhooks.alert-blacklist", true)) {
                        if (instance.isWebhookEmbed()) {
                            final Map<String, String> fields = new LinkedHashMap<>();
                            fields.put(instance.getRawMessage("webhook-field-player"), p.getName());
                            fields.put(instance.getRawMessage("webhook-field-client"), detail);
                            DiscordWebhook.sendEmbed(instance.getWebhookUrl(), instance.getRawMessage("webhook-embed-blacklist-title").replace("%player%", p.getName()),
                                    instance.getEmbedColor("blacklist", 0xFF5555), p.getName(), fields);
                        } else {
                            DiscordWebhook.send(instance.getWebhookUrl(), instance.getRawMessage("webhook-blacklist")
                                    .replace("%player%", p.getName()).replace("%brand%", detail));
                        }
                    }
                }
                default -> instance.getLogger().warning("Action inconnue dans blacklist.actions : " + action);
            }
        }
    }

    private void handleJoinWebhook(ClientDetectorExtra instance, String name, String brand, boolean bedrock) {
        if (!instance.isWebhookEnabled()) return;

        final boolean shouldSend = (instance.isWebhookAlertBedrock() && bedrock)
                || instance.isWebhookAllClients()
                || matchesAny(brand, instance.getWebhookAlertBrands());
        if (!shouldSend) return;

        if (instance.isWebhookEmbed()) {
            final Map<String, String> fields = new LinkedHashMap<>();
            fields.put(instance.getRawMessage("webhook-field-player"), name);
            fields.put(instance.getRawMessage("webhook-field-client"), brand);
            fields.put(instance.getRawMessage("webhook-field-bedrock"), instance.yesNo(bedrock).replaceAll("§.", ""));
            DiscordWebhook.sendEmbed(instance.getWebhookUrl(), instance.getRawMessage("webhook-embed-join-title").replace("%player%", name),
                    instance.getEmbedColor("join", 0x55FFFF), name, fields);
        } else {
            DiscordWebhook.send(instance.getWebhookUrl(), instance.getRawMessage("webhook-message")
                    .replace("%player%", name)
                    .replace("%brand%", brand)
                    .replace("%is_bedrock%", instance.yesNo(bedrock).replaceAll("§.", "")));
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e){
        final Player p = e.getPlayer();
        final UUID uuid = p.getUniqueId();
        String brand = playerToBrand.remove(uuid);

        if (brand == null) return;

        Set<Player> players = clientCache.get(brand);
        if (players == null) return;

        players.remove(p);
        if (players.isEmpty()) {
            clientCache.remove(brand);
        }
    }
}
