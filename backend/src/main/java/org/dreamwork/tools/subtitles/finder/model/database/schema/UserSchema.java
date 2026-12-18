package org.dreamwork.tools.subtitles.finder.model.database.schema;

import org.dreamwork.persistence.DatabaseSchema;

public class UserSchema extends DatabaseSchema {
    public UserSchema () {
        tableName = "sys_user";
        fields = new String[] {"id", "username", "password_hash", "display_name", "admin", "enabled", "created_at", "last_login_at"};
    }

    @Override
    public String getCreateDDL () {
        return """
create table if not exists sys_user (
    id              text        not null primary key,
    username        text        not null unique,
    password_hash   text        not null,
    display_name    text,
    admin           integer     not null default 0,
    enabled         integer     not null default 1,
    created_at      text        not null,
    last_login_at   text
)
""";
    }

    @Override
    public String getPrimaryKeyName () {
        return "id";
    }
}
