package santexfr.commands;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import santexfr.ClientDetectorExtra;
import santexfr.ClientMenu;
import santexfr.internal.HistoryManager;
import santexfr.internal.ModChannelListener;

import java.text.SimpleDateFormat;
import java.util.*;

@SuppressWarnings({"unused","UnusedReturnValue"})
public final class ExportCommand implements SubCommand{
    @Override
    public @NotNull List<String> names(){
        return List.of("export");
    }

    @Override
    public boolean execute(@NotNull CommandSender s,@NotNull String label,@NotNull String[] args){
        final ClientDetectorExtra instance=ClientDetectorExtra.getInstance();
        final String what=args.length>1?args[1].toLowerCase():"";
        if(!what.equals("history")&&!what.equals("stats"))return false;
        final long duration=args.length>2?CommandUtils.parseDuration(args[2]):0;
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
                    for(final Map.Entry<String,Integer> en:sorted)w.write(CommandUtils.csv(en.getKey())+","+en.getValue()+"\n");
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
}
