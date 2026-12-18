package org.dreamwork.tools.subtitles.finder.model.database.schema;

import org.dreamwork.persistence.DatabaseSchema;

public class SystemConfigSchema extends DatabaseSchema {
    public SystemConfigSchema () {
        tableName = "sys_config";
        fields = new String[] {"id", "value", "readonly", "remark"};
    }

    @Override
    public String getCreateDDL () {
        return """
create table if not exists sys_config (
    id                  text    not null primary key,
    value               text    not null,
    readonly            int     default 1,
    remark              text
)""";
    }

    @Override
    public String getPrimaryKeyName () {
        return "id";
    }
}