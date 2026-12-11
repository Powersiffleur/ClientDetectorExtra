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
                    st.executeUpdate("CREATE TABLE IF NOT EXISTS cde_violations (uuid VARCHAR(36) NOT NULL, reason VARCHAR(255) NOT NULL, time BIGINT NOT NULL, INDEX idx_v_uuid (uuid))");
                }else{
                    st.executeUpdate("CREATE TABLE IF NOT EXISTS history (uuid TEXT NOT NULL, name TEXT NOT NULL, brand TEXT NOT NULL, bedrock INTEGER NOT NULL, time INTEGER NOT NULL)");
                    st.executeUpdate("CREATE INDEX IF NOT EXISTS idx_history_uuid ON history(uuid)");
                    st.executeUpdate("CREATE INDEX IF NOT EXISTS idx_history_name ON history(name)");
                    st.executeUpdate("CREATE INDEX IF NOT EXISTS idx_history_time ON history(time)");
                    st.executeUpdate("CREATE TABLE IF NOT EXISTS violations (uuid TEXT NOT NULL, reason TEXT NOT NULL, time INTEGER NOT NULL)");
                    st.executeUpdate("CREATE INDEX IF NOT EXISTS idx_violations_uuid ON violations(uuid)");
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

    private @NotNull String violationsTable(){
        return mysql?"cde_violations":"violations";
    }

    /** Résumé d'un joueur pour /cdetect lookup. */
    public record Lookup(int joins,long firstSeen,long lastSeen,@NotNull String lastBrand,boolean lastBedrock,@NotNull Map<String,Integer> brands,int violations){}

    /** Supprime l'historique (et les infractions) plus ancien qu'une date. Renvoie le nombre de lignes supprimées. */
    public synchronized int purge(long before){
        int removed=0;
        try{
            for(final String t:new String[]{table(),violationsTable()}){
                try(PreparedStatement ps=connection().prepareStatement("DELETE FROM "+t+" WHERE time<?")){
                    ps.setLong(1,before);
                    removed+=ps.executeUpdate();
                }
            }
        }catch(SQLException e){
            plugin.getLogger().warning("Erreur historique (purge) : "+e.getMessage());
        }
        return removed;
    }

    /** Enregistre une infraction et renvoie le nombre d'infractions du joueur depuis "since" (celle-ci comprise). */
    public synchronized int addViolation(@NotNull UUID uuid,@NotNull String reason,long since){
        try{
            final Connection con=connection();
            try(PreparedStatement ps=con.prepareStatement("INSERT INTO "+violationsTable()+"(uuid,reason,time) VALUES(?,?,?)")){
                ps.setString(1,uuid.toString());
                ps.setString(2,reason.length()>255?reason.substring(0,255):reason);
                ps.setLong(3,System.currentTimeMillis());
                ps.executeUpdate();
            }
            try(PreparedStatement ps=con.prepareStatement("SELECT COUNT(*) FROM "+violationsTable()+" WHERE uuid=? AND time>=?")){
                ps.setString(1,uuid.toString());
                ps.setLong(2,since);
                try(ResultSet rs=ps.executeQuery()){
                    if(rs.next())return rs.getInt(1);
                }
            }
        }catch(SQLException e){
            plugin.getLogger().warning("Erreur historique (violation) : "+e.getMessage());
        }
        return 1;
    }

    public synchronized @Nullable Lookup lookup(@NotNull String name){
        try{
            final Connection con=connection();
            String uuid=null;
            int joins=0;
            long first=0,last=0;
            String lastBrand="";
            boolean lastBedrock=false;
            final Map<String,Integer> brands=new LinkedHashMap<>();
            try(PreparedStatement ps=con.prepareStatement("SELECT uuid,brand,bedrock,time FROM "+table()+" WHERE name=? ORDER BY time DESC")){
                ps.setString(1,name.toLowerCase());
                try(ResultSet rs=ps.executeQuery()){
                    while(rs.next()){
                        if(joins==0){
                            uuid=rs.getString(1);
                            lastBrand=rs.getString(2);
                            lastBedrock=rs.getInt(3)==1;
                            last=rs.getLong(4);
                        }
                        joins++;
                        first=rs.getLong(4);
                        brands.merge(rs.getString(2),1,Integer::sum);
                    }
                }
            }
            if(joins==0)return null;
            int violations=0;
            try(PreparedStatement ps=con.prepareStatement("SELECT COUNT(*) FROM "+violationsTable()+" WHERE uuid=?")){
                ps.setString(1,uuid);
                try(ResultSet rs=ps.executeQuery()){
                    if(rs.next())violations=rs.getInt(1);
                }
            }
            return new Lookup(joins,first,last,lastBrand,lastBedrock,brands,violations);
        }catch(SQLException e){
            plugin.getLogger().warning("Erreur historique (lookup) : "+e.getMessage());
            return null;
        }
    }

    /** Écrit l'historique depuis "since" au format CSV. Renvoie le nombre de lignes écrites. */
    public synchronized int exportCsv(long since,@NotNull java.io.Writer out)throws java.io.IOException{
        int count=0;
        out.write("uuid,name,brand,bedrock,date\n");
        final java.text.SimpleDateFormat fmt=new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        try(PreparedStatement ps=connection().prepareStatement("SELECT uuid,name,brand,bedrock,time FROM "+table()+" WHERE time>=? ORDER BY time DESC")){
            ps.setLong(1,since);
            try(ResultSet rs=ps.executeQuery()){
                while(rs.next()){
                    out.write(rs.getString(1)+","+rs.getString(2)+","+csv(rs.getString(3))+","+(rs.getInt(4)==1)+","+fmt.format(new java.util.Date(rs.getLong(5)))+"\n");
                    count++;
                }
            }
        }catch(SQLException e){
            throw new java.io.IOException(e.getMessage(),e);
        }
        return count;
    }

    static @NotNull String csv(@NotNull String value){
        if(value.contains(",")||value.contains("\"")||value.contains("\n"))return "\""+value.replace("\"","\"\"")+"\"";
        return value;
    }

    public synchronized void close(){
        try{
            if(connection!=null)connection.close();
        }catch(SQLException ignored){}
    }
}
