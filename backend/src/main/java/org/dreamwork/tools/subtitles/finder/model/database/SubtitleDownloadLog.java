package org.dreamwork.tools.subtitles.finder.model.database;

import org.dreamwork.persistence.ISchema;
import org.dreamwork.persistence.ISchemaField;
import org.dreamwork.tools.subtitles.finder.model.database.schema.SubtitleDownloadLogSchema;

import java.sql.Types;

/**
 * 字幕下载日志，对应表 subtitle_download_log。
 */
@ISchema (SubtitleDownloadLogSchema.class)
public class SubtitleDownloadLog {
    @ISchemaField (id = true, autoincrement = true, name = "id", type = Types.INTEGER)
    public long id;

    /** movie_repository.id */
    @ISchemaField ("repository_id")
    public String repositoryId;

    /** 影片相对于 repository.location 的路径 */
    @ISchemaField ("movie_path")
    public String moviePath;

    @ISchemaField ("download_time")
    public String downloadTime;

    /** success / fail */
    @ISchemaField ("result")
    public String result;

    /** 字幕文件实际保存路径 */
    @ISchemaField ("path")
    public String path;

    /** 失败原因 */
    @ISchemaField ("message")
    public String message;
}
