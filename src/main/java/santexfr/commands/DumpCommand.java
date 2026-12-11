package santexfr.commands;

import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.NotNull;
import santexfr.ClientDetectorExtra;

import java.util.*;

@SuppressWarnings({"unused","UnusedReturnValue"})
public final class DumpCommand implements SubCommand{
    @Override
    public @NotNull List<String> names(){
        return List.of("dump");
    }

    @Override
    public boolean execute(@NotNull CommandSender s,@NotNull String label,@NotNull String[] args){
        final ClientDetectorExtra instance=ClientDetectorExtra.getInstance();
        s.sendMessage(instance.getMessage("dump-generating"));
        santexfr.utils.HastebinUtils.uploadDump(s);
        return true;
    }
}
