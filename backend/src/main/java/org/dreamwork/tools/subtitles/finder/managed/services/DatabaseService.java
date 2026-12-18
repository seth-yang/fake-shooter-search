package org.dreamwork.tools.subtitles.finder.managed.services;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import org.dreamwork.db.SQLite;
import org.dreamwork.persistence.DatabaseSchema;
import org.dreamwork.tools.subtitles.finder.model.database.MovieRepository;
import org.dreamwork.tools.subtitles.finder.model.database.SystemConfig;
import org.dreamwork.tools.subtitles.finder.model.database.schema.MovieRepositorySchema;
import org.dreamwork.tools.subtitles.finder.model.database.schema.SubtitleDownloadLogSchema;
import org.dreamwork.tools.subtitles.finder.model.database.schema.SystemConfigSchema;
import org.dreamwork.tools.subtitles.finder.model.database.schema.UserSchema;
import org.dreamwork.util.StringUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Serializable;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Collection;
import java.util.List;

@Resource
public class DatabaseService {
    private final Logger logger = LoggerFactory.getLogger (DatabaseService.class);

    private volatile SQLite sqlite;

    @Resource
    public SQLite getSqlite () {
        if (sqlite == null) {
            synchronized (this) {
                if (sqlite == null) {
                    Path dir = Paths.get ("../database");
                    if (Files.notExists (dir)) {
                        try {
                            Files.createDirectories (dir);
                        } catch (IOException ex) {
                            dir = Paths.get (System.getProperty ("user.home"), ".subtitle-finder", "database");
                            if (Files.notExists (dir)) {
                                try {
                                    Files.createDirectories (dir);
                                } catch (IOException ioe) {
                                    throw new RuntimeException (ioe);
                                }
                            }
                        }
                    }

                    Path database = Paths.get (dir.toString (), "subtitle-finder.sqlite");
                    sqlite = SQLite.get (database.toString ());
                }
            }
        }

        return sqlite;
    }

    @PostConstruct
    public void init () {
        if (sqlite == null) {
            logger.warn ("cannot initial sqlite. break the application.");
            System.exit (-1);
            return;
        }

        DatabaseSchema.register (MovieRepositorySchema.class);
        DatabaseSchema.register (SystemConfigSchema.class);
        DatabaseSchema.register (SubtitleDownloadLogSchema.class);
        DatabaseSchema.register (UserSchema.class);

        try {
            // DDL 均为 create table if not exists，每次执行以兼容后续新增的表
            sqlite.createSchemas ();
            ensureRepositoryTypeColumn ();
            initData ();

            var version = getByPK (SystemConfig.class, "system.version");
            if (version != null) {
                logger.info ("subtitle finder v{} started", version.value);
            }
        } catch (Exception ex) {
            logger.error ("cannot initialize database. break the application", ex);
            System.exit (-2);
        }
    }

    public void save (Object item) {
        sqlite.save (item, false);
    }

    public void save (Collection<?> items) {
        sqlite.save (items, false);
    }

    public <T> T getByPK (Class<T> type, Serializable key) {
        return sqlite.getByPK (type, key);
    }

    public void update (Object... o) {
        sqlite.update (o);
    }

    public void delete (Class<?> type, Serializable... pk) {
        sqlite.delete (type, pk);
    }

    public List<SystemConfig> getSystemConfigs () {
        return sqlite.get (SystemConfig.class, null, "id");
    }

    public boolean exists (Class<?> type, Serializable key) {
        return sqlite.exists (type, key);
    }

    public List<MovieRepository> getMovieRepositories () {
        return sqlite.get (MovieRepository.class, null, "id");
    }

    public String getSystemConfigValue (String key) {
        SystemConfig config = getByPK (SystemConfig.class, key);
        return config == null ? null : config.value;
    }

    public boolean isDownloaded (String repositoryId, String moviePath) {
        return sqlite.exists (
                "select 1 from subtitle_download_log where repository_id = ? and movie_path = ? and result = 'success'",
                repositoryId, moviePath
        );
    }

    private void ensureRepositoryTypeColumn () {
        boolean exists = sqlite.exists (
                "select 1 from pragma_table_info('movie_repository') where name = 'type'");
        if (!exists) {
            sqlite.execute ("alter table movie_repository add column type text not null default 'Movie'");
            logger.info ("migrated movie_repository: added column type");
        }
    }

    private void initData () {
        ClassLoader loader = getClass ().getClassLoader ();
        try (var in = loader.getResourceAsStream ("1-initial-data.sql")) {
            if (in != null) {
                BufferedReader reader = new BufferedReader (new InputStreamReader (in, StandardCharsets.UTF_8));
                String line;
                StringBuilder builder = new StringBuilder ();
                while ((line = reader.readLine ()) != null) {
                    if (StringUtil.isEmpty (line)) {
                        continue;
                    }
                    line = line.trim ();

                    if (!builder.isEmpty ()) {
                        builder.append ("\r\n");
                    }
                    builder.append (line);
                    if (line.endsWith (";")) {
                        sqlite.execute (builder.toString ());
                        builder = new StringBuilder ();
                    }
                }
            }
        } catch (IOException ex) {
            logger.warn (ex.getMessage (), ex);
        }
    }
}