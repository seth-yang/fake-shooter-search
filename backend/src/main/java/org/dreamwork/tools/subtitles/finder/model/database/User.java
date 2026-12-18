package org.dreamwork.tools.subtitles.finder.model.database;

import org.dreamwork.persistence.ISchema;
import org.dreamwork.persistence.ISchemaField;
import org.dreamwork.tools.subtitles.finder.model.database.schema.UserSchema;

import java.sql.Types;

/**
 * 系统用户，对应表 sys_user。
 */
@ISchema (UserSchema.class)
public class User {
    @ISchemaField (id = true, name = "id")
    public String id;

    @ISchemaField ("username")
    public String username;

    /** 格式：迭代次数:salt(Base64):hash(Base64) */
    @ISchemaField ("password_hash")
    public String passwordHash;

    @ISchemaField ("display_name")
    public String displayName;

    @ISchemaField (name = "admin", type = Types.INTEGER)
    public int admin;

    @ISchemaField (name = "enabled", type = Types.INTEGER)
    public int enabled;

    @ISchemaField ("created_at")
    public String createdAt;

    @ISchemaField ("last_login_at")
    public String lastLoginAt;
}
