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
                final int limit=Math.max(1,instance.getConfig().getInt("history.max-entries-shown",10));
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
