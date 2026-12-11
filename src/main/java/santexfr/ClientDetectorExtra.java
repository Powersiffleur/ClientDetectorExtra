package santexfr;

import com.cjcrafter.foliascheduler.FoliaCompatibility;
import com.cjcrafter.foliascheduler.ServerImplementation;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bstats.bukkit.Metrics;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;
import santexfr.api.ClientDetectorAPI;
import santexfr.internal.BrandMessageListener;
import santexfr.internal.ClientDetectorProvider;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

@SuppressWarnings({"unused","UnusedReturnValue"})
public final class ClientDetectorExtra extends JavaPlugin{
    //VARIABLES(INSTANCES)
    private static ServerImplementation serverImplementation;

    private static ClientDetectorExtra instance;
    private static ClientDetectorAPI api;

    //VARIABLES(CONFIG)
    private boolean checkForUpdate;
    private boolean notifyConsole;
    private boolean notifyAdmin;
    private String adminPermission;
    private String cachedPrefix;

    private boolean webhookEnabled;
    private String webhookUrl;
    private boolean webhookAllClients;
    private boolean webhookAlertBedrock;
    private List<String>webhookAlertBrands;
    private boolean webhookAlertChange;
    private boolean webhookEmbed;
    private Settings settings;
    private org.bukkit.NamespacedKey alertsKey;

    private santexfr.internal.HistoryManager historyManager;

    private final@NotNull ConcurrentHashMap<@NotNull String,@NotNull String>msgCache=new ConcurrentHashMap<>();
    private final@NotNull ConcurrentHashMap<@NotNull String,@NotNull String>rawMiniCache=new ConcurrentHashMap<>();
    private final@NotNull ConcurrentHashMap<@NotNull String,@NotNull List<@NotNull String>>listMsgCache=new ConcurrentHashMap<>();

    //METHODS(INSTANCES)
    @Override
    public void onEnable(){
        instance=this;
        alertsKey=new org.bukkit.NamespacedKey(this,"alerts_off");
        api=new ClientDetectorProvider();

        serverImplementation=new FoliaCompatibility(this).getServerImplementation();

        saveDefaultConfig();
        loadConfiguration();

        final var command=getCommand("clientdetector");
        if(command!=null){
            command.setExecutor(new ClientCommand());
            command.setTabCompleter(new ClientTabCompleter());
        }

        getServer().getPluginManager().registerEvents(new DetectorManager(),this);
        getServer().getPluginManager().registerEvents(new ClientMenu(),this);
        getServer().getMessenger().registerIncomingPluginChannel(this,"minecraft:brand",new BrandMessageListener());
        getServer().getPluginManager().registerEvents(new santexfr.internal.ModChannelListener(),this);

        if(getConfig().getBoolean("history.enabled",true)){
            historyManager=new santexfr.internal.HistoryManager(this);
            if(!historyManager.init())historyManager=null;
            else{
                //Écritures groupées : la file d'attente est vidée toutes les 3 secondes
                final santexfr.internal.HistoryManager hm=historyManager;
                getServerImplementation().async().runAtFixedRate(hm::flush,60L,60L);
            }
            if(historyManager!=null&&settings.historyRetentionDays>0){
                final int days=settings.historyRetentionDays;
                final santexfr.internal.HistoryManager hm=historyManager;
                getServerImplementation().async().runNow(()->{
                    final int removed=hm.purge(System.currentTimeMillis()-days*86_400_000L);
                    if(removed>0)getLogger().info("Historique : "+removed+" entrée(s) de plus de "+days+" jours supprimée(s).");
                });
            }
        }

        if(getServer().getPluginManager().getPlugin("PlaceholderAPI")!=null){
            new santexfr.internal.ClientPlaceholders(this).register();
            getLogger().info("PlaceholderAPI détecté, placeholders enregistrés.");
        }

        final Metrics metrics=new Metrics(this,30634);

        //UPDATER
        if(checkForUpdate)Updater.checkForUpdates();
    }

    @Override
    public void onDisable(){
        msgCache.clear();
        if(historyManager!=null)historyManager.close();
    }

    public@org.jetbrains.annotations.Nullable santexfr.internal.HistoryManager getHistoryManager(){
        return historyManager;
    }

    //METHODS(STATICS)
    public static@NotNull ClientDetectorExtra getInstance(){
        return instance;
    }
    public static ServerImplementation getServerImplementation(){
        return serverImplementation;
    }

    //METHODS(CONFIG)
    public void loadConfiguration(){
        reloadConfig();
        this.settings=new Settings(getConfig());
        this.checkForUpdate=getConfig().getBoolean("check-for-update",true);
        this.notifyConsole=getConfig().getBoolean("notify-console",true);
        this.notifyAdmin=getConfig().getBoolean("notify-admin",true);
        this.adminPermission=getConfig().getString("permission","clientdetector.admin");

        msgCache.clear();
        listMsgCache.clear();
        rawMiniCache.clear();

        //LANG
        final String lang=getConfig().getString("language","fr").toLowerCase();
        for(final String l:new String[]{"fr","en"}){
            if(!new java.io.File(getDataFolder(),"lang/"+l+".yml").exists())saveResource("lang/"+l+".yml",false);
        }
        java.io.File langFile=new java.io.File(getDataFolder(),"lang/"+lang+".yml");
        if(!langFile.exists()){
            getLogger().warning("Langue introuvable : "+lang+", utilisation de fr.");
            langFile=new java.io.File(getDataFolder(),"lang/fr.yml");
        }
        final org.bukkit.configuration.file.YamlConfiguration langCfg=org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(langFile);
        final java.io.InputStream def=getResource("lang/"+(lang.equals("en")?"en":"fr")+".yml");
        if(def!=null)langCfg.setDefaults(org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(new java.io.InputStreamReader(def,java.nio.charset.StandardCharsets.UTF_8)));

        final java.util.Map<String,Object>raw=new java.util.LinkedHashMap<>();
        //Clés par défaut (jar) d'abord, pour qu'un vieux fichier de langue reçoive les nouvelles clés
        if(langCfg.getDefaults()!=null){
            final ConfigurationSection defSection=langCfg.getDefaults().getConfigurationSection("messages");
            if(defSection!=null)for(final String k:defSection.getKeys(false))raw.put(k,defSection.get(k));
        }
        final ConfigurationSection langSection=langCfg.getConfigurationSection("messages");
        if(langSection!=null)for(final String k:langSection.getKeys(false))raw.put(k,langSection.get(k));
        final ConfigurationSection legacy=getConfig().getConfigurationSection("messages");
        if(legacy!=null)for(final String k:legacy.getKeys(false))raw.put(k,legacy.get(k));

        final String prefix=String.valueOf(raw.getOrDefault("prefix",""));
        this.cachedPrefix=color(prefix);

        for(final java.util.Map.Entry<String,Object>en:raw.entrySet()){
            final String key=en.getKey();
            if(key.equals("prefix"))continue;
            if(key.startsWith("webhook-")){
                msgCache.put(key,String.valueOf(en.getValue()));
                continue;
            }
            if(en.getValue() instanceof List<?> list){
                listMsgCache.put(key,list.stream().map(o->color(String.valueOf(o))).collect(java.util.stream.Collectors.toList()));
                continue;
            }
            final String rawMsg=String.valueOf(en.getValue());
            rawMiniCache.put(key,prefix+rawMsg);
            msgCache.put(key,color(rawMsg));
            msgCache.put(key+"_prefixed",color(prefix+rawMsg));
        }

        final ConfigurationSection webhookSection=getConfig().getConfigurationSection("webhooks");
        if(webhookSection==null)return;

        this.webhookEnabled=webhookSection.getBoolean("enabled",false);
        this.webhookUrl=webhookSection.getString("url","");
        this.webhookAllClients=webhookSection.getBoolean("all-clients",false);
        this.webhookAlertBedrock=webhookSection.getBoolean("alert-bedrock",false);
        this.webhookAlertBrands=webhookSection.getStringList("alert-brands");

        this.webhookAlertChange=webhookSection.getBoolean("alert-client-change",true);
        this.webhookEmbed=webhookSection.getBoolean("embed.enabled",true);
        final String legacyWebhookMsg=webhookSection.getString("message");
        if(legacyWebhookMsg!=null)msgCache.put("webhook-message",legacyWebhookMsg);
    }

    private@NotNull String color(@NotNull String text){
        if(text.isEmpty())return"";

        try {
            return LegacyComponentSerializer.legacySection().serialize(
                    MiniMessage.miniMessage().deserialize(text)
            );
        }catch(Exception e){
            getLogger().warning("Erreur de format MiniMessage dans la config : "+text);
            return text;
        }
    }
    
    //API
    public boolean isWebhookEnabled(){
        return webhookEnabled;
    }
    public String getWebhookUrl(){
        return webhookUrl;
    }
    public boolean isWebhookAllClients(){
        return webhookAllClients;
    }
    public boolean isWebhookAlertBedrock(){
        return webhookAlertBedrock;
    }
    public List<String>getWebhookAlertBrands(){
        return webhookAlertBrands;
    }


    public boolean isWebhookAlertChange(){
        return webhookAlertChange;
    }

    /** Log détaillé, seulement si "debug: true" dans la config. */
    public void debug(@NotNull String message){
        if(settings!=null&&settings.debug)getLogger().info("[DEBUG] "+message);
    }

    public@NotNull Settings getSettings(){
        return settings;
    }

    public boolean isWebhookEmbed(){
        return webhookEmbed;
    }

    /** Couleur d'embed configurée (webhooks.embed.colors.<type>). */
    public int getEmbedColor(@NotNull String type,int def){
        return santexfr.utils.DiscordWebhook.color(getConfig().getString("webhooks.embed.colors."+type),def);
    }

    /** true si l'admin reçoit les alertes (désactivables avec /cdetect alerts, sauvegardé sur le joueur). */
    public boolean hasAlerts(@NotNull org.bukkit.entity.Player p){
        return !p.getPersistentDataContainer().has(alertsKey,org.bukkit.persistence.PersistentDataType.BYTE);
    }

    /** Active/désactive les alertes d'un admin et renvoie le nouvel état. */
    public boolean toggleAlerts(@NotNull org.bukkit.entity.Player p){
        if(hasAlerts(p)){
            p.getPersistentDataContainer().set(alertsKey,org.bukkit.persistence.PersistentDataType.BYTE,(byte)1);
            return false;
        }
        p.getPersistentDataContainer().remove(alertsKey);
        return true;
    }

    public@NotNull String yesNo(boolean b){
        return getRawMessage(b?"bool-yes":"bool-no");
    }

    /** Envoie un message (préfixé) à tous les admins et éventuellement à la console. */
    public void broadcastAdmins(@NotNull String message){
        getServerImplementation().global().run(()->{
            if(notifyAdmin)for(final org.bukkit.entity.Player p:getServer().getOnlinePlayers())
                if(p.hasPermission(adminPermission)&&hasAlerts(p))p.sendMessage(message);
            if(notifyConsole)getServer().getConsoleSender().sendMessage(message);
        });
    }

    /** Message préfixé en Component (garde les click/hover MiniMessage). */
    public@NotNull net.kyori.adventure.text.Component getComponent(@NotNull String key,@NotNull java.util.Map<String,String>placeholders){
        String raw=rawMiniCache.getOrDefault(key,"<red>Missing msg: "+key);
        for(final java.util.Map.Entry<String,String>e:placeholders.entrySet())
            raw=raw.replace(e.getKey(),MiniMessage.miniMessage().escapeTags(e.getValue()));
        return MiniMessage.miniMessage().deserialize(raw);
    }

    public@NotNull String getMessage(@NotNull String key){
        return msgCache.getOrDefault(key+"_prefixed","§cMissing msg: "+key);
    }
    public@NotNull String getRawMessage(@NotNull String key){
        return msgCache.getOrDefault(key,"§cMissing msg: "+key);
    }

    public@NotNull List<String>getMessageList(@NotNull String key){
        return listMsgCache.getOrDefault(key,java.util.Collections.singletonList("§cMissing list: "+key));
    }

    public@NotNull String getPrefix(){
        return this.cachedPrefix;
    }

    public boolean isNotifyConsole(){
        return this.notifyConsole;
    }
    public boolean isNotifyAdmin(){
        return this.notifyAdmin;
    }
    public@NotNull String getAdminPermission(){
        return this.adminPermission;
    }

    //METHODS(API)
    public static@NotNull ClientDetectorAPI getApi() {
        if(api==null)throw new IllegalStateException("ClientDetectorAPI isn't fully loaded!");
        return api;
    }
}