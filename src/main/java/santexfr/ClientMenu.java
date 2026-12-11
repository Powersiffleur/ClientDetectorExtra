package santexfr;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.jetbrains.annotations.NotNull;
import santexfr.api.ClientDetectorAPI;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@SuppressWarnings({"unused","UnusedReturnValue"})
public class ClientMenu implements Listener {
    private static final int ITEMS_PER_PAGE=45;

    private static @NotNull String getMsg(@NotNull String key){
        return ClientDetectorExtra.getInstance().getRawMessage(key);
    }

    private static @NotNull ItemStack createItem(@NotNull Material mat,@NotNull String name){
        final ItemStack item=new ItemStack(mat);
        final ItemMeta meta=item.getItemMeta();
        if(meta != null){
            meta.setDisplayName(name);
            item.setItemMeta(meta);
        }
        return item;
    }

    private static void addNavigation(@NotNull Inventory inv,int page,int totalItems,boolean isSubMenu){
        if(page > 0)
            inv.setItem(45,createItem(Material.ARROW,getMsg("gui-previous-page")));

        if(isSubMenu)
            inv.setItem(49,createItem(Material.BARRIER,getMsg("gui-back-button")));

        if((page+1) * ITEMS_PER_PAGE < totalItems)
            inv.setItem(53,createItem(Material.ARROW,getMsg("gui-next-page")));
    }

    public static void openMainMenu(@NotNull Player player,int page){
        final ClientDetectorAPI api=ClientDetectorExtra.getApi();
        final List<String> brands=new ArrayList<>(api.getActiveClientBrands());

        final String title=getMsg("gui-main-title").replace("%page%",String.valueOf(page+1));
        final Inventory inv=Bukkit.createInventory(null,54,title);

        int start=page * ITEMS_PER_PAGE;
        int end=Math.min(start+ITEMS_PER_PAGE,brands.size());

        for (int i=start; i < end; i++){
            final String brand=brands.get(i);
            final ItemStack item=new ItemStack(Material.BOOK);
            final ItemMeta meta=item.getItemMeta();
            meta.setDisplayName("§b"+brand);

            final List<String> lore=ClientDetectorExtra.getInstance().getMessageList("gui-client-lore").stream()
                    .map(line -> line.replace("%count%",String.valueOf(api.getPlayersByClientBrand(brand).size())))
                    .collect(Collectors.toList());

            meta.setLore(lore);
            item.setItemMeta(meta);
            inv.addItem(item);
        }

        addNavigation(inv,page,brands.size(),false);
        player.openInventory(inv);
    }

    public static void openPlayerListMenu(@NotNull Player player,@NotNull String brand,int page){
        final ClientDetectorAPI api=ClientDetectorExtra.getApi();
        final List<Player> players=api.getPlayersByClientBrand(brand);

        final String title=getMsg("gui-sub-title")
                .replace("%brand%",brand)
                .replace("%page%",String.valueOf(page+1));

        final Inventory inv=Bukkit.createInventory(null,54,title);

        final int start=page * ITEMS_PER_PAGE;
        final int end=Math.min(start+ITEMS_PER_PAGE,players.size());

        for (int i=start; i < end; i++){
            final Player target=players.get(i);
            final ItemStack head=new ItemStack(Material.PLAYER_HEAD);
            final SkullMeta meta=(SkullMeta) head.getItemMeta();
            meta.setOwningPlayer(target);
            meta.setDisplayName("§e"+target.getName());

            final List<String> lore=ClientDetectorExtra.getInstance().getMessageList("gui-player-lore").stream()
                    .map(line -> line.replace("%uuid%",target.getUniqueId().toString())
                            .replace("%is_bedrock%",ClientDetectorExtra.getInstance().yesNo(api.isBedrock(target))))
                    .collect(Collectors.toList());

            meta.setLore(lore);
            head.setItemMeta(meta);
            inv.addItem(head);
        }

        addNavigation(inv,page,players.size(),true);
        player.openInventory(inv);
    }

    public static void openActionMenu(Player admin,Player target){
        final String title=getMsg("gui-action-title").replace("%player%",target.getName());
        Inventory inv=Bukkit.createInventory(null,27,title);

        inv.setItem(10,createItem(Material.ENDER_PEARL,getMsg("gui-action-teleport")));
        inv.setItem(11,createItem(Material.IRON_DOOR,getMsg("gui-action-kick")));
        inv.setItem(12,createItem(Material.NAME_TAG,getMsg("gui-action-uuid")));
        inv.setItem(14,createItem(Material.COMMAND_BLOCK,getMsg("gui-action-mods")));
        inv.setItem(15,createItem(Material.CLOCK,getMsg("gui-action-history")));
        inv.setItem(16,createItem(Material.BARRIER,getMsg("gui-back-button")));

        admin.openInventory(inv);
    }

    public static void openModsMenu(@NotNull Player admin,@NotNull Player target){
        final Inventory inv=Bukkit.createInventory(null,54,getMsg("gui-mods-title").replace("%player%",target.getName()));
        final List<String> mods=ClientDetectorExtra.getApi().getMods(target);
        if(mods.isEmpty()){
            inv.setItem(22,createItem(Material.GRAY_DYE,ClientDetectorExtra.getInstance().getRawMessage("mods-empty").replace("%player%",target.getName())));
        }else{
            for(int i=0;i<Math.min(45,mods.size());i++)inv.setItem(i,createItem(Material.PAPER,"§f"+mods.get(i)));
        }
        inv.setItem(49,createItem(Material.BARRIER,getMsg("gui-back-button")));
        admin.openInventory(inv);
    }

    public static void openHistoryMenu(@NotNull Player admin,@NotNull Player target){
        final ClientDetectorExtra inst=ClientDetectorExtra.getInstance();
        ClientDetectorExtra.getApi().getHistory(target.getName(),45).thenAccept(entries->
                ClientDetectorExtra.getServerImplementation().entity(admin).run(()->{
                    if(!admin.isOnline())return;
                    final Inventory inv=Bukkit.createInventory(null,54,getMsg("gui-history-title").replace("%player%",target.getName()));
                    final java.text.SimpleDateFormat fmt=new java.text.SimpleDateFormat("dd/MM/yyyy HH:mm");
                    if(entries.isEmpty()){
                        inv.setItem(22,createItem(Material.GRAY_DYE,inst.getRawMessage(ClientDetectorExtra.getApi().isHistoryEnabled()?"history-empty":"history-disabled")));
                    }else{
                        for(int i=0;i<entries.size();i++){
                            final santexfr.api.HistoryEntry en=entries.get(i);
                            final ItemStack item=createItem(Material.MAP,"§b"+en.brand());
                            final ItemMeta meta=item.getItemMeta();
                            meta.setLore(List.of("§7"+fmt.format(new java.util.Date(en.time())),"§7Bedrock: §f"+inst.yesNo(en.bedrock())));
                            item.setItemMeta(meta);
                            inv.setItem(i,item);
                        }
                    }
                    inv.setItem(49,createItem(Material.BARRIER,getMsg("gui-back-button")));
                    admin.openInventory(inv);
                }));
    }

    @EventHandler
    public void onClick(InventoryClickEvent e){
        final String title=e.getView().getTitle();
        final String mainRoot=getMsg("gui-main-title").split("%page%")[0];
        final String subRoot=getMsg("gui-sub-title").split("%brand%")[0];
        final String actionRoot=getMsg("gui-action-title").split("%player%")[0];

        final String modsRoot=getMsg("gui-mods-title").split("%player%")[0];
        final String historyRoot=getMsg("gui-history-title").split("%player%")[0];

        if(!title.startsWith(mainRoot) && !title.startsWith(subRoot) && !title.startsWith(actionRoot)
                && !title.startsWith(modsRoot) && !title.startsWith(historyRoot)) return;

        e.setCancelled(true);
        final ItemStack current=e.getCurrentItem();
        if(current == null || !current.hasItemMeta()) return;

        final Player player=(Player) e.getWhoClicked();
        final String name=current.getItemMeta().getDisplayName();
        
        if(title.startsWith(modsRoot)||title.startsWith(historyRoot)){
            if(name.equals(getMsg("gui-back-button"))){
                final String root=title.startsWith(modsRoot)?modsRoot:historyRoot;
                final Player target=Bukkit.getPlayerExact(org.bukkit.ChatColor.stripColor(title.replace(root,"")));
                if(target!=null)openActionMenu(player,target);
                else openMainMenu(player,0);
            }
            return;
        }

        if(title.startsWith(actionRoot)){
            final ClientDetectorExtra inst=ClientDetectorExtra.getInstance();
            final String targetName=org.bukkit.ChatColor.stripColor(title.replace(actionRoot,""));
            final Player target=Bukkit.getPlayerExact(targetName);
            final boolean isAction=name.equals(getMsg("gui-action-teleport"))||name.equals(getMsg("gui-action-kick"))||name.equals(getMsg("gui-action-uuid"))
                    ||name.equals(getMsg("gui-action-mods"))||name.equals(getMsg("gui-action-history"));
            if(isAction&&target==null){
                player.sendMessage(inst.getMessage("target-offline"));
                player.closeInventory();
            }else if(name.equals(getMsg("gui-action-teleport"))){
                player.teleportAsync(target.getLocation());
                player.sendMessage(inst.getMessage("teleported").replace("%player%",target.getName()));
                player.closeInventory();
            }else if(name.equals(getMsg("gui-action-kick"))){
                final String kickMsg=getMsg("kicked-by-admin");
                ClientDetectorExtra.getServerImplementation().entity(target).run(()->target.kick(
                        net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.legacySection().deserialize(kickMsg)));
                player.sendMessage(inst.getMessage("kick-done").replace("%player%",target.getName()));
                player.closeInventory();
            }else if(name.equals(getMsg("gui-action-uuid"))){
                player.sendMessage(inst.getComponent("uuid-copy",java.util.Map.of(
                        "%player%",target.getName(),"%uuid%",target.getUniqueId().toString())));
                player.closeInventory();
            }else if(name.equals(getMsg("gui-action-mods"))){
                openModsMenu(player,target);
            }else if(name.equals(getMsg("gui-action-history"))){
                openHistoryMenu(player,target);
            }else if(name.equals(getMsg("gui-back-button"))){
                openMainMenu(player,0);
            }
            return;
        }
        
        int currentPage=0;
        try {
            final String[] parts=title.split("Page ");
            if(parts.length > 1) currentPage=Integer.parseInt(parts[1].replaceAll("[^0-9]",""))-1;
        } catch (Exception ignored){}

        if(name.equals(getMsg("gui-previous-page"))){
            if(title.startsWith(mainRoot)) openMainMenu(player,currentPage-1);
            else openPlayerListMenu(player,extractBrand(title,subRoot),currentPage-1);
        }else if(name.equals(getMsg("gui-next-page"))){
            if(title.startsWith(mainRoot)) openMainMenu(player,currentPage+1);
            else openPlayerListMenu(player,extractBrand(title,subRoot),currentPage+1);
        }else if(name.equals(getMsg("gui-back-button"))){
            openMainMenu(player,0);
        }else if(title.startsWith(mainRoot) && current.getType() == Material.BOOK){
            openPlayerListMenu(player,name.replace("§b",""),0);
        }else if(title.startsWith(subRoot) && current.getType() == Material.PLAYER_HEAD){
            Player target=Bukkit.getPlayerExact(org.bukkit.ChatColor.stripColor(name));
            if(target != null) openActionMenu(player,target);
        }
    }

    private @NotNull String extractBrand(@NotNull String title,@NotNull String root){
        return title.replace(root,"").split(" \\(")[0];
    }
}