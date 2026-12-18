package org.dreamwork.tools.subtitles.finder.model.database;

import org.dreamwork.persistence.ISchema;
import org.dreamwork.persistence.ISchemaField;
import org.dreamwork.tools.subtitles.finder.model.database.schema.SystemConfigSchema;

@ISchema (SystemConfigSchema.class)
public class SystemConfig {
    @ISchemaField (id = true, name = "id")
    public String id;

    @ISchemaField ("value")
    public String value;

    @ISchemaField ("readonly")
    public Integer readonly;

    @ISchemaField ("remark")
    public String remark;
}