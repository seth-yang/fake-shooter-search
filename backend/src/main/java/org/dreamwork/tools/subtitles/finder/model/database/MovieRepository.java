package org.dreamwork.tools.subtitles.finder.model.database;

import org.dreamwork.persistence.ISchema;
import org.dreamwork.persistence.ISchemaField;
import org.dreamwork.tools.subtitles.finder.model.database.schema.MovieRepositorySchema;

@ISchema (MovieRepositorySchema.class)
public class MovieRepository {
    /** 电影仓库：按单部影片处理字幕。 */
    public static final String TYPE_MOVIE = "Movie";
    /** 剧集仓库：压缩包内多集字幕后全部展开保留。 */
    public static final String TYPE_TV = "TV";

    @ISchemaField (id = true, name = "id")
    public String id;

    @ISchemaField ("name")
    public String name;

    @ISchemaField ("location")
    public String location;

    @ISchemaField ("type")
    public String type;
}