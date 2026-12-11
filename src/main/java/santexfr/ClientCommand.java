package santexfr;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import santexfr.internal.HistoryManager;
import santexfr.internal.ModChannelListener;

import java.text.SimpleDateFormat;
import java.util.*;

@SuppressWarnings({"unused","UnusedReturnValue"})
public class ClientCommand implements CommandExecutor{
    private static final int BAR_LENGTH=10;

    /** Envoie les lignes de stats triées avec barre de progression. */
    private static void sendStats(@NotNull CommandSender s,@NotNull String header,@NotNull Map<String,Integer> stats,int total){
        final ClientDetectorExtra instance=ClientDetectorExtra.getInstance();
        s.sendMessage(header);
        if(total==0||stats.isEmpty()){
            s.sendMessage(instance.getMessage("stats-empty"));
            return;
        }
        final List<Map.Entry<String,Integer>> sorted=new ArrayList<>(stats.entrySet());
        sorted.sort(Map.Entry.<String,Integer>comparingByValue().reversed());
        for(final Map.Entry<String,Integer> entry:sorted){
            final double percent=Math.min(100.0,(entry.getValue()*100.0)/total);
            final int filled=(int)Math.round(percent/100.0*BAR_LENGTH);
            final String bar="§a"+"█".repeat(filled)+"§8"+"█".repeat(BAR_LENGTH-filled);
            s.sendMessage(instance.getRawMessage("stats-line")
                    .replace("%brand%",entry.getKey())
                    .replace("%count%",String.valueOf(entry.getValue()))
                    .replace("%bar%",bar)
                    .replace("%percent%",String.format("%.1f",percent)));
        }
    }

    private static @NotNull String csv(@NotNull String value){
        if(value.contains(",")||value.contains("\"")||value.contains("\n"))return "\""+value.replace("\"","\"\"")+"\"";
        return value;
    }

    /** "30m", "24h", "7d", "2w" -> millisecondes, ou -1 si invalide. */
    static long parseDuration(@NotNull String input){
        final java.util.regex.Matcher m=java.util.regex.Pattern.compile("(\\d+)([mhdw])").matcher(input.toLowerCase());
        if(!m.matches())return -1;
        final long n=Long.parseLong(m.group(1));
        return switch(m.group(2)){
            case "m"->n*60_000L;
            case "h"->n*3_600_000L;
            case "d"->n*86_400_000L;
            default->n*604_800_000L;
        };
    }

    @Override
    public boolean onCommand(@NotNull CommandSender s,@NotNull Command command,@NotNull String label,@NotNull String[] args){
        final ClientDetectorExtra instance=ClientDetectorExtra.getInstance();

        if(!s.hasPermission(instance.getAdminPermission())){
            s.sendMessage(instance.getMessage("no-permission"));
            return true;
        }

        final String sub=args.length>0?args[0].toLowerCase():"";

        switch(sub){
            case "stats"->{
                if(args.length>1){
                    final long duration=parseDuration(args[1]);
                    if(duration<=0){
                        s.sendMessage(instance.getMessage("stats-bad-duration"));
                        return true;
                    }
                    final HistoryManager history=instance.getHistoryManager();
                    if(history==null){
                        s.sendMessage(instance.getMessage("history-disabled"));
                        return true;
                    }
                    final String period=args[1];
                    ClientDetectorExtra.getServerImplementation().async().runNow(()->{
                        final long since=System.currentTimeMillis()-duration;
                        final Map<String,Integer> merged=new HashMap<>();
                        history.getStatsSince(since).forEach((brand,count)->
                                merged.merge(ClientDetectorExtra.getApi().getBaseBrand(brand),count,Integer::sum));
                        sendStats(s,instance.getMessage("stats-header-period").replace("%period%",period),merged,history.getUniquePlayersSince(since));
                    });
                    return true;
                }
                sendStats(s,instance.getMessage("stats-header"),ClientDetectorExtra.getApi().getGlobalStats(),Bukkit.getOnlinePlayers().size());
                return true;
            }
            case "alerts"->{
                if(!(s instanceof Player p)){
                    s.sendMessage(instance.getMessage("player-only"));
                    return true;
                }
                s.sendMessage(instance.getMessage(instance.toggleAlerts(p)?"alerts-on":"alerts-off"));
                return true;
            }
            case "reload"->{
                instance.loadConfiguration();
                s.sendMessage(instance.getMessage("reload"));
                return true;
            }
            case "gui","menu"->{
                if(s instanceof Player p)ClientMenu.openMainMenu(p,0);
                else s.sendMessage(instance.getMessage("player-only"));
                return true;
            }
            case "info","check"->{
                if(args.length<2)break;
                final Player target=Bukkit.getPlayer(args[1]);
                if(target==null){
                    s.sendMessage(instance.getMessage("player-not-found"));
                    return true;
                }
                s.sendMessage(instance.getPrefix()+instance.getRawMessage("player-check")
                        .replace("%target%",target.getName())
                        .replace("%brand%",ClientDetectorExtra.getApi().getClientBrand(target))
                        .replace("%is_bedrock%",instance.yesNo(ClientDetectorExtra.getApi().isBedrock(target))));
                return true;
            }
            case "list"->{
                if(args.length<2)break;
                final String query=String.join(" ",Arrays.copyOfRange(args,1,args.length)).toLowerCase();
                final List<String> names=new ArrayList<>();
                for(final Player p:Bukkit.getOnlinePlayers()){
                    final String brand=ClientDetectorExtra.getApi().getClientBrand(p);
                    if(brand.toLowerCase().contains(query)||(query.equals("bedrock")&&ClientDetectorExtra.getApi().isBedrock(p)))
                        names.add(p.getName());
                }
                if(names.isEmpty())s.sendMessage(instance.getMessage("list-empty").replace("%brand%",query));
                else s.sendMessage(instance.getMessage("list-result")
                        .replace("%brand%",query)
                        .replace("%count%",String.valueOf(names.size()))
                        .replace("%players%",String.join("§7, §f",names)));
                return true;
            }
            case "mods"->{
                if(args.length<2)break;
                final Player target=Bukkit.getPlayer(args[1]);
                if(target==null){
                    s.sendMessage(instance.getMessage("player-not-found"));
                    return true;
                }
                final List<String> mods=ModChannelListener.getMods(target);
                if(mods.isEmpty())s.sendMessage(instance.getMessage("mods-empty").replace("%player%",target.getName()));
                else s.sendMessage(instance.getMessage("mods-result")
                        .replace("%player%",target.getName())
                        .replace("%count%",String.valueOf(mods.size()))
                        .replace("%mods%",String.join("§7, §f",mods)));
                return true;
            }
            case "history"->{
                if(args.length<2)break;
                final HistoryManager history=instance.getHistoryManager();
                if(history==null){
                    s.sendMessage(instance.getMessage("history-disabled"));
                    return true;
                }
                final String name=args[1];
                final int limit=instance.getSettings().historyMaxShown;
                ClientDetectorExtra.getServerImplementation().async().runNow(()->{
                    final List<santexfr.api.HistoryEntry> entries=history.getHistory(name,limit);
                    final SimpleDateFormat fmt=new SimpleDateFormat("dd/MM/yyyy HH:mm");
                    final List<String> lines=new ArrayList<>();
                    if(entries.isEmpty()){
                        lines.add(instance.getMessage("history-empty"));
                    }else{
                        lines.add(instance.getMessage("history-header").replace("%player%",name));
                        for(final santexfr.api.HistoryEntry e:entries)
                            lines.add(instance.getRawMessage("history-line")
                                    .replace("%date%",fmt.format(new Date(e.time())))
                                    .replace("%brand%",e.brand())
                                    .replace("%is_bedrock%",instance.yesNo(e.bedrock())));
                    }
                    lines.forEach(s::sendMessage);
                });
                return true;
            }
            case "lookup"->{
                if(args.length<2)break;
                final HistoryManager history=instance.getHistoryManager();
                if(history==null){
                    s.sendMessage(instance.getMessage("history-disabled"));
                    return true;
                }
                final String name=args[1];
                ClientDetectorExtra.getServerImplementation().async().runNow(()->{
                    final HistoryManager.Lookup l=history.lookup(name);
                    if(l==null){
                        s.sendMessage(instance.getMessage("history-empty"));
                        return;
                    }
                    final SimpleDateFormat fmt=new SimpleDateFormat("dd/MM/yyyy HH:mm");
                    final List<Map.Entry<String,Integer>> brands=new ArrayList<>(l.brands().entrySet());
                    brands.sort(Map.Entry.<String,Integer>comparingByValue().reversed());
                    final List<String> parts=new ArrayList<>();
                    for(final Map.Entry<String,Integer> b:brands)parts.add(b.getKey()+" §8(§a"+b.getValue()+"§8)§f");
                    final Player online=Bukkit.getPlayerExact(name);
                    for(final String line:instance.getMessageList("lookup")){
                        s.sendMessage(line
                                .replace("%player%",name)
                                .replace("%status%",instance.getRawMessage(online!=null?"lookup-online":"lookup-offline"))
                                .replace("%last_brand%",l.lastBrand())
                                .replace("%is_bedrock%",instance.yesNo(l.lastBedrock()))
                                .replace("%joins%",String.valueOf(l.joins()))
                                .replace("%first_seen%",fmt.format(new Date(l.firstSeen())))
                                .replace("%last_seen%",fmt.format(new Date(l.lastSeen())))
                                .replace("%brands%",String.join("§7, §f",parts))
                                .replace("%violations%",String.valueOf(l.violations())));
                    }
                });
                return true;
            }
            case "export"->{
                final String what=args.length>1?args[1].toLowerCase():"";
                if(!what.equals("history")&&!what.equals("stats"))break;
                final long duration=args.length>2?parseDuration(args[2]):0;
                if(duration<0){
                    s.sendMessage(instance.getMessage("stats-bad-duration"));
                    return true;
                }
                final HistoryManager history=instance.getHistoryManager();
                if(history==null&&(what.equals("history")||duration>0)){
                    s.sendMessage(instance.getMessage("history-disabled"));
                    return true;
                }
                //Stats en ligne : calculées maintenant, sur le thread de la commande
                final Map<String,Integer> online=ClientDetectorExtra.getApi().getGlobalStats();
                ClientDetectorExtra.getServerImplementation().async().runNow(()->{
                    final java.io.File dir=new java.io.File(instance.getDataFolder(),"exports");
                    dir.mkdirs();
                    final String stamp=new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date());
                    final java.io.File file=new java.io.File(dir,what+"-"+stamp+".csv");
                    try(java.io.Writer w=new java.io.OutputStreamWriter(new java.io.FileOutputStream(file),java.nio.charset.StandardCharsets.UTF_8)){
                        final int rows;
                        if(what.equals("history")){
                            rows=history.exportCsv(duration>0?System.currentTimeMillis()-duration:0L,w);
                        }else{
                            final Map<String,Integer> stats;
                            if(duration>0){
                                stats=new HashMap<>();
                                history.getStatsSince(System.currentTimeMillis()-duration).forEach((b,c)->
                                        stats.merge(ClientDetectorExtra.getApi().getBaseBrand(b),c,Integer::sum));
                            }else stats=online;
                            w.write("client,players\n");
                            final List<Map.Entry<String,Integer>> sorted=new ArrayList<>(stats.entrySet());
                            sorted.sort(Map.Entry.<String,Integer>comparingByValue().reversed());
                            for(final Map.Entry<String,Integer> en:sorted)w.write(csv(en.getKey())+","+en.getValue()+"\n");
                            rows=sorted.size();
                        }
                        s.sendMessage(instance.getMessage("export-done")
                                .replace("%rows%",String.valueOf(rows))
                                .replace("%file%","plugins/"+instance.getName()+"/exports/"+file.getName()));
                    }catch(Exception ex){
                        s.sendMessage(instance.getMessage("export-error").replace("%error%",String.valueOf(ex.getMessage())));
                    }
                });
                return true;
            }
            case "dump"->{
                s.sendMessage(instance.getMessage("dump-generating"));
                santexfr.utils.HastebinUtils.uploadDump(s);
                return true;
            }
            default->{}
        }

        for(final String line:instance.getMessageList("help"))s.sendMessage(line.replace("%label%",label));
        return true;
    }
}
