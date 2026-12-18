package org.dreamwork.tools.subtitles.finder.model.database.schema;

import org.dreamwork.persistence.DatabaseSchema;

public class SubtitleDownloadLogSchema extends DatabaseSchema {
    public SubtitleDownloadLogSchema () {
        tableName = "subtitle_download_log";
        fields = new String[] {"id", "repository_id", "movie_path", "download_time", "result", "path", "message"};
    }

    @Override
    public String getCreateDDL () {
        return """
create table if not exists subtitle_download_log (
    id              integer primary key autoincrement,
    repository_id   text    not null,
    movie_path      text    not null,
    download_time   text    not null,
    result          text    not null,
    path            text,
    message         text
)
""";
    }

    @Override
    public String getPrimaryKeyName () {
        return "id";
    }
}
