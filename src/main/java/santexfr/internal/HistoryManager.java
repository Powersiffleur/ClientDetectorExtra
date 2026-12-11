package santexfr.internal;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import santexfr.ClientDetectorExtra;

import java.io.File;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Historique des clients stocké en SQLite (plugins/ClientDetectorExtra/history.db). Toutes les méthodes sont bloquantes : à appeler en async. */
public class HistoryManager{
    public record Entry(@NotNull String brand,boolean bedrock,long time){}

    private final ClientDetectorExtra plugin;
    private Connection connection;

    public HistoryManager(@NotNull ClientDetectorExtra plugin){
        this.plugin=plugin;
    }

    public boolean init(){
        try{
            Class.forName("org.sqlite.JDBC");
            plugin.getDataFolder().mkdirs();
            connection=DriverManager.getConnection("jdbc:sqlite:"+new File(plugin.getDataFolder(),"history.db").getAbsolutePath());
            try(Statement st=connection.createStatement()){
                st.executeUpdate("CREATE TABLE IF NOT EXISTS history (uuid TEXT NOT NULL, name TEXT NOT NULL, brand TEXT NOT NULL, bedrock INTEGER NOT NULL, time INTEGER NOT NULL)");
                st.executeUpdate("CREATE INDEX IF NOT EXISTS idx_history_uuid ON history(uuid)");
                st.executeUpdate("CREATE INDEX IF NOT EXISTS idx_history_name ON history(name)");
            }
            return true;
        }catch(Exception e){
            plugin.getLogger().warning("Impossible d'initialiser l'historique SQLite : "+e.getMessage());
            return false;
        }
    }

    /** Enregistre une connexion et renvoie le client de la connexion précédente (ou null). */
    public synchronized @Nullable String record(@NotNull UUID uuid,@NotNull String name,@NotNull String brand,boolean bedrock){
        String previous=null;
        try{
            try(PreparedStatement ps=connection.prepareStatement("SELECT brand FROM history WHERE uuid=? ORDER BY time DESC LIMIT 1")){
                ps.setString(1,uuid.toString());
                try(ResultSet rs=ps.executeQuery()){
                    if(rs.next())previous=rs.getString(1);
                }
            }
            try(PreparedStatement ps=connection.prepareStatement("INSERT INTO history(uuid,name,brand,bedrock,time) VALUES(?,?,?,?,?)")){
                ps.setString(1,uuid.toString());
                ps.setString(2,name.toLowerCase());
                ps.setString(3,brand);
                ps.setInt(4,bedrock?1:0);
                ps.setLong(5,System.currentTimeMillis());
                ps.executeUpdate();
            }
        }catch(SQLException e){
            plugin.getLogger().warning("Erreur SQLite (record) : "+e.getMessage());
        }
        return previous;
    }

    public synchronized @NotNull List<Entry> getHistory(@NotNull String name,int limit){
        final List<Entry> list=new ArrayList<>();
        try(PreparedStatement ps=connection.prepareStatement("SELECT brand,bedrock,time FROM history WHERE name=? ORDER BY time DESC LIMIT ?")){
            ps.setString(1,name.toLowerCase());
            ps.setInt(2,limit);
            try(ResultSet rs=ps.executeQuery()){
                while(rs.next())list.add(new Entry(rs.getString(1),rs.getInt(2)==1,rs.getLong(3)));
            }
        }catch(SQLException e){
            plugin.getLogger().warning("Erreur SQLite (history) : "+e.getMessage());
        }
        return list;
    }

    public synchronized void close(){
        try{
            if(connection!=null)connection.close();
        }catch(SQLException ignored){}
    }
}
