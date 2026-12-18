package org.dreamwork.tools.subtitles.finder.model.database.schema;

import org.dreamwork.persistence.DatabaseSchema;

public class MovieRepositorySchema extends DatabaseSchema {
    public MovieRepositorySchema () {
        tableName = "movie_repository";
        fields = new String[] {"id", "name", "location", "type"};
    }

    @Override
    public String getCreateDDL () {
        return """
create table if not exists movie_repository (
    id          text        not null primary key,
    name        text        not null,
    location    text,
    type        text        not null default 'Movie'
)
""";
    }

    @Override
    public String getPrimaryKeyName () {
        return "id";
    }
}
