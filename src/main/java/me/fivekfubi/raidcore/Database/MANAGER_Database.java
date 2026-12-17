package me.fivekfubi.raidcore.Database;

import me.fivekfubi.raidcore.Config.Data.DATA_Config;
import me.fivekfubi.raidcore.Cooldown.Data.DATA_Cooldown_saved;
import me.fivekfubi.raidcore.Database.Data.DB_DATA;
import me.fivekfubi.raidcore.Database.Data.DB_DATA_Column;
import me.fivekfubi.raidcore.Economy.Data.DATA_Discount;
import me.fivekfubi.raidcore.GUI.Data.DATA_Storage;
import me.fivekfubi.raidcore.Hologram.Data.DATA_Hologram_placed;
import me.fivekfubi.raidcore.Music.Data.DATA_Music;
import me.fivekfubi.raidcore.Particle.Data.DATA_Particle_placed;
import me.fivekfubi.raidcore.Variable.Data.DATA_Variable;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.lang.reflect.Field;
import java.sql.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Function;

import static me.fivekfubi.raidcore.RaidCore.*;

public class MANAGER_Database {

    public final Map<JavaPlugin, Map<String/*database name*/, DB_DATA>> registered_databases = new ConcurrentHashMap<>();

    public synchronized void register_database(
            JavaPlugin plugin,
            String database_name,
            Map<String, ?> map_instance,
            Class<?> data_class,
            LinkedHashMap<String/*column name*/, DB_DATA_Column> columns
    ){
        try {
            DB_DATA database_data = new DB_DATA();

            database_data.sql_select = generate_select_query(database_name);
            database_data.sql_update = generate_update_query(database_name, new LinkedList<>(columns.keySet()));
            database_data.sql_insert = generate_insert_query(database_name, new LinkedList<>(columns.keySet()));
            database_data.sql_delete = generate_delete_query(database_name);

            database_data.plugin = plugin;
            database_data.database_name = database_name;
            database_data.data_class = data_class;
            database_data.original_instance = map_instance;
            database_data.columns = columns;

            Field id_field = data_class.getDeclaredField("id");
            id_field.setAccessible(true);
            database_data.id_field = id_field;

            // ---------------------------------------------------------------------------------------------------------
            // ---------------------------------------------------------------------------------------------------------

            Map<String, String> columns_map = new LinkedHashMap<>();
            for (String column_name : columns.keySet()){
                DB_DATA_Column col = columns.get(column_name);
                columns_map.put(column_name, col.operation);
            }
            database_data.columns_map = columns_map;

            File data_folder = plugin.getDataFolder();
            File database_folder = new File(data_folder, "Database");
            if (!database_folder.exists()) database_folder.mkdirs();

            File database_file = new File(database_folder, database_name + ".db");
            boolean has_data = database_file.length() > 0;

            Connection connection = DriverManager.getConnection(
                    "jdbc:sqlite:" + database_file.getAbsolutePath()
            );
            database_data.connection = connection;
            if (has_data) backup_database(connection, plugin.getDataFolder(), database_name);

            String query = generate_data_query(database_name, columns_map);
            try (Statement statement = connection.createStatement()) {
                statement.execute(query);
            }
            update_database_schema(connection, database_name, columns_map);

            // ---------------------------------------------------------------------------------------------------------
            // ---------------------------------------------------------------------------------------------------------

            registered_databases
                    .computeIfAbsent(plugin, k -> new HashMap<>())
                    .put(database_name, database_data);

            // populate
            try {
                ConcurrentHashMap<String, Object> loaded = get_database(plugin, database_name);
                if (loaded != null && !loaded.isEmpty()) {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> target = (Map<String, Object>) map_instance;
                    synchronized (target) {
                        target.clear();
                        target.putAll(loaded);
                    }
                }
            } catch (Throwable t) {
                utils.error_message("<white>Failed to populate cache for " + database_name, t);
            }

        } catch (Throwable t) {
            utils.error_message("<white>Database error " + database_name, t);
            return;
        }
    }

    public void backup_database(Connection connection, File data_folder, String database_name) {
        try {
            FileConfiguration config = m_config.get_config_data(CORE_NAME, List.of("config.yml")).config;
            if (!config.getBoolean("database.backup.enabled", true)) return;

            File backup_folder = new File(new File(data_folder, config.getString("database.backup.folder", "Backups")), database_name);
            if (!backup_folder.exists()) backup_folder.mkdirs();

            String time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss-SSS"));
            File backup_file = new File(backup_folder, time + ".db");
            try (Statement statement = connection.createStatement()) {
                statement.execute("VACUUM INTO '" + backup_file.getAbsolutePath().replace("'", "''") + "'");
            }

            int keep = config.getInt("database.backup.keep", 5);
            File[] backups = backup_folder.listFiles((folder, name) -> name.endsWith(".db"));
            if (keep <= 0 || backups == null) return;

            Arrays.sort(backups);
            for (int i = 0; i < backups.length - keep; i++) backups[i].delete();
        } catch (Throwable t) {
            utils.error_message("<white>Failed to back up database " + database_name, t);
        }
    }

    public void register_default(){
        Class<?> discount_class = DATA_Discount.class;
        Map<Class<?>, LinkedHashMap<String, DB_DATA_Column>> discount_columns =
                DB_DATA_Builder.build(discount_class)
                        .register("plugin", null, null, String.class, null)
                        .register("player_name", null, null, String.class, null)
                        .register("player_uuid", null, null, String.class, null)
                        .register("discount", null, null, double.class, "0")
                        .register("decrease_offline", null, null, boolean.class, "0")
                        .register("seconds", null, null, int.class, "0")
                        .build();

        register_database(
                CORE,
                "discounts",
                m_discount.discount_cache,
                discount_class,
                discount_columns.get(discount_class)
        );

        Class<?> storage_class = DATA_Storage.class;
        Map<Class<?>, LinkedHashMap<String, DB_DATA_Column>> storage_columns =
                DB_DATA_Builder.build(storage_class)
                        .register("uid", null, null, String.class, "")
                        .register("allowed_players", null, null, String.class, "")
                        .register("data", null, null, String.class, "")
                        .register("slots", null, null, int.class, "18")
                        .build();

        register_database(
                CORE,
                "storages",
                m_storage.storage_cache,
                storage_class,
                storage_columns.get(storage_class)
        );

        Class<?> music_class = DATA_Music.class;
        Map<Class<?>, LinkedHashMap<String, DB_DATA_Column>> music_columns =
                DB_DATA_Builder.build(music_class)
                        .register("name", null, null, String.class, "Untitled")
                        .register("delay", null, null, int.class, "5")
                        .register("steps", null, null, int.class, "16")
                        .register("loop", null, null, boolean.class, "0")
                        .register("start_step", null, null, int.class, "-1")
                        .register("end_step", null, null, int.class, "-1")
                        .register("data", "deserialize", "serialize", String.class, "")
                        .build();

        register_database(
                CORE,
                "music",
                m_music.music_cache,
                music_class,
                music_columns.get(music_class)
        );

        Class<?> particle_class = DATA_Particle_placed.class;
        Map<Class<?>, LinkedHashMap<String, DB_DATA_Column>> particle_columns =
                DB_DATA_Builder.build(particle_class)
                        .register("plugin", null, null, String.class, "")
                        .register("path", null, null, String.class, "")
                        .register("world", null, null, String.class, "")
                        .register("x", null, null, double.class, "0")
                        .register("y", null, null, double.class, "0")
                        .register("z", null, null, double.class, "0")
                        .register("yaw", null, null, double.class, "0")
                        .register("pitch", null, null, double.class, "0")
                        .build();

        register_database(
                CORE,
                "particles",
                m_particle.placed_cache,
                particle_class,
                particle_columns.get(particle_class)
        );

        Class<?> cooldown_class = DATA_Cooldown_saved.class;
        Map<Class<?>, LinkedHashMap<String, DB_DATA_Column>> cooldown_columns =
                DB_DATA_Builder.build(cooldown_class)
                        .register("plugin", null, null, String.class, "")
                        .register("player_uuid", null, null, String.class, "")
                        .register("cooldown_key", null, null, String.class, "")
                        .register("start_time", null, null, long.class, "0")
                        .register("end_time", null, null, long.class, "0")
                        .build();

        register_database(
                CORE,
                "cooldowns",
                m_cooldown.saved_cache,
                cooldown_class,
                cooldown_columns.get(cooldown_class)
        );

        Class<?> variable_class = DATA_Variable.class;
        Map<Class<?>, LinkedHashMap<String, DB_DATA_Column>> variable_columns =
                DB_DATA_Builder.build(variable_class)
                        .register("owner", null, null, String.class, "")
                        .register("name", null, null, String.class, "")
                        .register("val", null, null, String.class, "")
                        .build();

        register_database(
                CORE,
                "variables",
                m_variable.variable_cache,
                variable_class,
                variable_columns.get(variable_class)
        );

        Class<?> hologram_class = DATA_Hologram_placed.class;
        Map<Class<?>, LinkedHashMap<String, DB_DATA_Column>> hologram_columns =
                DB_DATA_Builder.build(hologram_class)
                        .register("plugin", null, null, String.class, "")
                        .register("path", null, null, String.class, "")
                        .register("linked", null, null, boolean.class, "0")
                        .register("world", null, null, String.class, "")
                        .register("x", null, null, double.class, "0")
                        .register("y", null, null, double.class, "0")
                        .register("z", null, null, double.class, "0")
                        .register("data", null, null, String.class, "")
                        .build();

        register_database(
                CORE,
                "holograms",
                m_hologram.placed_cache,
                hologram_class,
                hologram_columns.get(hologram_class)
        );
    }

    public long DATABASE_UPDATE_INTERVAL = 60L;
    public synchronized void load() {
        DATA_Config config_data = m_config.get_config_data(CORE_NAME, List.of("config.yml"));
        FileConfiguration config = config_data.config;

        DATABASE_UPDATE_INTERVAL = config.getInt("database.update-interval");

        for (JavaPlugin plugin : registered_databases.keySet()) {
            Map<String, DB_DATA> plugin_databases = registered_databases.get(plugin);
            if (plugin_databases == null || plugin_databases.isEmpty()) continue;

            for (String table_name : plugin_databases.keySet()) {
                DB_DATA database_data = plugin_databases.get(table_name);

                try {
                    if (database_data.connection == null || database_data.connection.isClosed()) {
                        File data_folder = database_data.plugin.getDataFolder();
                        File database_folder = new File(data_folder, "Database");
                        if (!database_folder.exists()) database_folder.mkdirs();

                        database_data.connection = DriverManager.getConnection(
                                "jdbc:sqlite:" + new File(database_folder, table_name + ".db").getAbsolutePath()
                        );
                    }

                    update_database_schema(database_data.connection, table_name, database_data.columns_map);
                } catch (Throwable t) {
                    utils.error_message("<white>Database error, disabling...", t);
                    Bukkit.getPluginManager().disablePlugin(plugin);
                    return;
                }
            }
        }
    }

    public synchronized void update_databases(){
        for (JavaPlugin plugin : registered_databases.keySet()){
            Map<String/*database name*/, DB_DATA> plugin_databases = registered_databases.get(plugin);
            if (plugin_databases == null || plugin_databases.isEmpty()) continue;

            for (String database_name : plugin_databases.keySet()){
                DB_DATA database_data = plugin_databases.get(database_name);
                if (database_data == null) continue;

                try (PreparedStatement pstmt_update = database_data.connection.prepareStatement(database_data.sql_update);
                     PreparedStatement pstmt_insert = database_data.connection.prepareStatement(database_data.sql_insert);
                     PreparedStatement pstmt_select_all_ids = database_data.connection.prepareStatement(database_data.sql_select);
                     PreparedStatement pstmt_delete = database_data.connection.prepareStatement(database_data.sql_delete)) {

                    ResultSet result_set = pstmt_select_all_ids.executeQuery();
                    Set<String> db_ids = new HashSet<>();
                    while (result_set.next()) {
                        db_ids.add(result_set.getString("id"));
                    }


                    database_data.connection.setAutoCommit(false);

                    for (Object data_instance : database_data.original_instance.values()) {
                        DB_DATA_Column first_col = database_data.columns.values().iterator().next();
                        if (first_col.id_getter == null)
                            throw new IllegalStateException("Missing id_getter for " + database_name);
                        String id = (String) first_col.id_getter.apply(data_instance);

                        db_ids.remove(id);
                        if (database_data.failed_ids.contains(id)) continue; // never overwrite a row that failed to load

                        int param_index = 1;
                        for (String column_name : database_data.columns.keySet()) {
                            DB_DATA_Column col = database_data.columns.get(column_name);
                            Function<Object, Object> getter = col.getters.get(column_name);
                            Object value = getter.apply(data_instance);
                            pstmt_update.setObject(param_index++, value);
                        }
                        pstmt_update.setString(param_index, id); // WHERE id
                        pstmt_update.addBatch();

                        int insert_index = 1;
                        pstmt_insert.setString(insert_index++, id); // WHERE id
                        for (String column_name : database_data.columns.keySet()) {
                            DB_DATA_Column col = database_data.columns.get(column_name);
                            Function<Object, Object> getter = col.getters.get(column_name);
                            Object value = getter.apply(data_instance);
                            pstmt_insert.setObject(insert_index++, value);
                        }
                        pstmt_insert.addBatch();
                    }

                    pstmt_update.executeBatch();
                    pstmt_insert.executeBatch();

                    if (!database_data.load_failed){
                        db_ids.removeAll(database_data.failed_ids);
                        for (String id : db_ids) {
                            pstmt_delete.setString(1, id);
                            pstmt_delete.addBatch();
                        }
                        pstmt_delete.executeBatch();
                    }

                    database_data.connection.commit();
                } catch (Throwable t) {
                    rollback(database_data.connection);
                    utils.error_message("<white>Failed to save database " + database_name, t);
                } finally {
                    restore_auto_commit(database_data.connection);
                }
            }
        }
    }

    public void rollback(Connection connection){
        try {
            if (!connection.getAutoCommit()) connection.rollback();
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }
    public void restore_auto_commit(Connection connection){
        try {
            connection.setAutoCommit(true);
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }



    public ConcurrentHashMap<String, Object> get_database(JavaPlugin plugin, String database_name) {
        Map<String, DB_DATA> plugin_databases = registered_databases.get(plugin);
        if (plugin_databases == null || plugin_databases.isEmpty()) return null;

        DB_DATA database_data = plugin_databases.get(database_name);
        if (database_data == null) return null;

        ConcurrentHashMap<String, Object> data_map = new ConcurrentHashMap<>();
        String sql = "SELECT * FROM " + database_name;

        try (PreparedStatement pstmt = database_data.connection.prepareStatement(sql)) {
            ResultSet rs = pstmt.executeQuery();

            Class<?> data_class = database_data.data_class;
            if (data_class == null) throw new IllegalStateException("Cannot determine data class for " + database_name);

            while (rs.next()) {
                String row_id = rs.getString("id");
                try {
                    Object instance = data_class.getDeclaredConstructor().newInstance();

                    if (database_data.id_field != null) {
                        database_data.id_field.set(instance, row_id);
                    }

                    for (String column_name : database_data.columns.keySet()) {
                        DB_DATA_Column col = database_data.columns.get(column_name);
                        Object value = rs.getObject(column_name);

                        BiConsumer<Object, Object> setter = col.setters.get(column_name);
                        if (setter != null) {
                            setter.accept(instance, value);
                        } else {
                            try {
                                Field f = data_class.getDeclaredField(column_name);
                                f.setAccessible(true);
                                f.set(instance, value);
                            } catch (NoSuchFieldException ignored) {}
                        }
                    }

                    String id = (String) database_data.id_field.get(instance);
                    data_map.put(id, instance);
                } catch (Throwable t) {
                    database_data.failed_ids.add(row_id);
                    utils.error_message("<white>Failed to load row '" + row_id + "' from " + database_name + ", it will be left untouched.", t);
                }
            }

        } catch (Throwable t) {
            database_data.load_failed = true;
            utils.error_message("<white>Failed to load database " + database_name + ", no rows will be deleted from it.", t);
        }

        return data_map;
    }

    public synchronized void close_databases() {
        for (JavaPlugin plugin : registered_databases.keySet()){
            Map<String, DB_DATA> plugin_databases = registered_databases.get(plugin);
            for (DB_DATA database_data : plugin_databases.values()) {
                try {
                    if (database_data.connection != null && !database_data.connection.isClosed()) {
                        database_data.connection.close();
                    }
                } catch (SQLException e) {
                    e.printStackTrace();
                }
            }
        }
    }
    public synchronized void update_database_schema(Connection connection, String table_name, Map<String, String> columns) {
        try {
            connection.setAutoCommit(false);

            Set<String> existing_columns = new HashSet<>();
            try (ResultSet result_set = connection.getMetaData().getColumns(null, null, table_name, null)) {
                while (result_set.next()) {
                    existing_columns.add(result_set.getString("COLUMN_NAME"));
                }
            }

            // add first, so the copy below can select every new column
            for (Map.Entry<String, String> entry : columns.entrySet()) {
                if (!existing_columns.contains(entry.getKey())) {
                    String alter_query = "ALTER TABLE " + table_name + " ADD COLUMN " + entry.getKey() + " " + entry.getValue() + ";";
                    try (Statement statement = connection.createStatement()) {
                        statement.execute(alter_query);
                    }
                }
            }

            Set<String> unused_columns = new HashSet<>(existing_columns);
            unused_columns.removeAll(columns.keySet());
            unused_columns.remove("id");
            if (!unused_columns.isEmpty()) {
                String temp_table = table_name + "_new";
                String column_list = String.join(", ", columns.keySet());
                try (Statement statement = connection.createStatement()) {
                    statement.execute("DROP TABLE IF EXISTS " + temp_table);
                    statement.execute(generate_data_query(temp_table, columns));
                    statement.execute("INSERT INTO " + temp_table + " (id, " + column_list + ") SELECT id, " + column_list + " FROM " + table_name);
                    statement.execute("DROP TABLE " + table_name);
                    statement.execute("ALTER TABLE " + temp_table + " RENAME TO " + table_name);
                }
            }

            connection.commit();
        } catch (Throwable t) {
            rollback(connection);
            utils.error_message("<white>Failed to update database schema.", t);
        } finally {
            restore_auto_commit(connection);
        }
    }

    public String generate_data_query(String table_name, Map<String, String> columns) {
        StringBuilder query = new StringBuilder("CREATE TABLE IF NOT EXISTS " + table_name + " (\n");
        query.append("id TEXT PRIMARY KEY,\n");
        for (Map.Entry<String, String> entry : columns.entrySet()) {
            query.append(entry.getKey()).append(" ").append(entry.getValue()).append(",\n");
        }
        query.setLength(query.length() - 2);
        query.append("\n);");
        return query.toString();
    }
    public String generate_update_query(String table_name, List<String> columns) {
        StringBuilder query = new StringBuilder("UPDATE " + table_name + " SET ");
        for (String column : columns) {
            query.append(column).append(" = ?, ");
        }
        query.setLength(query.length() - 2);
        query.append(" WHERE ").append("id").append(" = ?");
        return query.toString();
    }
    public String generate_insert_query(String table_name, List<String> columns) {
        StringBuilder query = new StringBuilder("INSERT OR IGNORE INTO " + table_name + " (");
        query.append("id, ");
        for (String column : columns) {
            query.append(column).append(", ");
        }
        query.setLength(query.length() - 2);
        query.append(") VALUES (");
        query.append("?, ");
        query.append("?, ".repeat(columns.size()));
        query.setLength(query.length() - 2);
        query.append(")");
        return query.toString();
    }
    public String generate_select_query(String table_name) {
        return "SELECT id FROM " + table_name;
    }
    public String generate_delete_query(String table_name) {
        return "DELETE FROM " + table_name + " WHERE id = ?";
    }

    @SuppressWarnings("unchecked")
    public <T> Map<String, T> cast_map(Map<String, Object> raw) {
        return (Map<String, T>) raw;
    }

}
