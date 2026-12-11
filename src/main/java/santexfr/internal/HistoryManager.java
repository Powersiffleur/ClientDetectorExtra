package santexfr.internal;

import org.bukkit.configuration.ConfigurationSection;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import santexfr.ClientDetectorExtra;
import santexfr.api.HistoryEntry;

import java.io.File;
import java.sql.*;
import java.util.*;

/** Historique des clients en SQLite ou MySQL. Toutes les méthodes sont bloquantes : à appeler en async. */
public class HistoryManager{
    private final ClientDetectorExtra plugin;
    private Connection connection;
    private boolean mysql;
    private String url,user,password;

    public HistoryManager(@NotNull ClientDetectorExtra plugin){
        this.plugin=plugin;
    }

    public boolean init(){
        try{
            mysql=plugin.getConfig().getString("history.storage","sqlite").equalsIgnoreCase("mysql");
            if(mysql){
                final ConfigurationSection c=plugin.getConfig().getConfigurationSection("history.mysql");
                if(c==null)throw new IllegalStateException("history.mysql section missing");
                url="jdbc:mysql://"+c.getString("host","localhost")+":"+c.getInt("port",3306)+"/"+c.getString("database","minecraft")
                        +"?useSSL="+c.getBoolean("ssl",false)+"&autoReconnect=true&characterEncoding=utf8";
                user=c.getString("username","root");
                password=c.getString("password","");
            }else{
                Class.forName("org.sqlite.JDBC");
                plugin.getDataFolder().mkdirs();
                url="jdbc:sqlite:"+new File(plugin.getDataFolder(),"history.db").getAbsolutePath();
            }
            final Connection con=connection();
            try(Statement st=con.createStatement()){
                if(mysql){
                    st.executeUpdate("CREATE TABLE IF NOT EXISTS cde_history (uuid VARCHAR(36) NOT NULL, name VARCHAR(16) NOT NULL, brand VARCHAR(255) NOT NULL, bedrock TINYINT NOT NULL, time BIGINT NOT NULL, INDEX idx_uuid (uuid), INDEX idx_name (name), INDEX idx_time (time))");
                }else{
                    st.executeUpdate("CREATE TABLE IF NOT EXISTS history (uuid TEXT NOT NULL, name TEXT NOT NULL, brand TEXT NOT NULL, bedrock INTEGER NOT NULL, time INTEGER NOT NULL)");
                    st.executeUpdate("CREATE INDEX IF NOT EXISTS idx_history_uuid ON history(uuid)");
                    st.executeUpdate("CREATE INDEX IF NOT EXISTS idx_history_name ON history(name)");
                    st.executeUpdate("CREATE INDEX IF NOT EXISTS idx_history_time ON history(time)");
                }
            }
            plugin.getLogger().info("Historique connecté ("+(mysql?"MySQL":"SQLite")+").");
            return true;
        }catch(Exception e){
            plugin.getLogger().warning("Impossible d'initialiser l'historique : "+e.getMessage());
            return false;
        }
    }

    private @NotNull String table(){
        return mysql?"cde_history":"history";
    }

    private @NotNull Connection connection()throws SQLException{
        if(connection==null||connection.isClosed()||(mysql&&!connection.isValid(2))){
            connection=mysql?DriverManager.getConnection(url,user,password):DriverManager.getConnection(url);
        }
        return connection;
    }

    /** Enregistre une connexion et renvoie le client de la connexion précédente (ou null). */
    public synchronized @Nullable String record(@NotNull UUID uuid,@NotNull String name,@NotNull String brand,boolean bedrock){
        String previous=null;
        try{
            final Connection con=connection();
            try(PreparedStatement ps=con.prepareStatement("SELECT brand FROM "+table()+" WHERE uuid=? ORDER BY time DESC LIMIT 1")){
                ps.setString(1,uuid.toString());
                try(ResultSet rs=ps.executeQuery()){
                    if(rs.next())previous=rs.getString(1);
                }
            }
            try(PreparedStatement ps=con.prepareStatement("INSERT INTO "+table()+"(uuid,name,brand,bedrock,time) VALUES(?,?,?,?,?)")){
                ps.setString(1,uuid.toString());
                ps.setString(2,name.toLowerCase());
                ps.setString(3,brand.length()>255?brand.substring(0,255):brand);
                ps.setInt(4,bedrock?1:0);
                ps.setLong(5,System.currentTimeMillis());
                ps.executeUpdate();
            }
        }catch(SQLException e){
            plugin.getLogger().warning("Erreur historique (record) : "+e.getMessage());
        }
        return previous;
    }

    public synchronized @NotNull List<HistoryEntry> getHistory(@NotNull String name,int limit){
        final List<HistoryEntry> list=new ArrayList<>();
        try(PreparedStatement ps=connection().prepareStatement("SELECT brand,bedrock,time FROM "+table()+" WHERE name=? ORDER BY time DESC LIMIT ?")){
            ps.setString(1,name.toLowerCase());
            ps.setInt(2,limit);
            try(ResultSet rs=ps.executeQuery()){
                while(rs.next())list.add(new HistoryEntry(rs.getString(1),rs.getInt(2)==1,rs.getLong(3)));
            }
        }catch(SQLException e){
            plugin.getLogger().warning("Erreur historique (history) : "+e.getMessage());
        }
        return list;
    }

    /** Nombre de joueurs uniques par client depuis une date (millisecondes). */
    public synchronized @NotNull Map<String,Integer> getStatsSince(long since){
        final Map<String,Integer> map=new LinkedHashMap<>();
        try(PreparedStatement ps=connection().prepareStatement("SELECT brand,COUNT(DISTINCT uuid) FROM "+table()+" WHERE time>=? GROUP BY brand")){
            ps.setLong(1,since);
            try(ResultSet rs=ps.executeQuery()){
                while(rs.next())map.put(rs.getString(1),rs.getInt(2));
            }
        }catch(SQLException e){
            plugin.getLogger().warning("Erreur historique (stats) : "+e.getMessage());
        }
        return map;
    }

    /** Nombre de joueurs uniques depuis une date (millisecondes). */
    public synchronized int getUniquePlayersSince(long since){
        try(PreparedStatement ps=connection().prepareStatement("SELECT COUNT(DISTINCT uuid) FROM "+table()+" WHERE time>=?")){
            ps.setLong(1,since);
            try(ResultSet rs=ps.executeQuery()){
                if(rs.next())return rs.getInt(1);
            }
        }catch(SQLException e){
            plugin.getLogger().warning("Erreur historique (stats) : "+e.getMessage());
        }
        return 0;
    }

    public synchronized void close(){
        try{
            if(connection!=null)connection.close();
        }catch(SQLException ignored){}
    }
}
