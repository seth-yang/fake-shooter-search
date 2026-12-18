package org.dreamwork.tools.subtitles.finder.model;

import org.dreamwork.tools.subtitles.finder.model.database.User;

/**
 * 对外输出的用户信息，避免把 password_hash 序列化到响应中。
 */
public class UserInfo {
    public final String id;
    public final String username;
    public final String displayName;
    public final boolean admin;
    public final boolean enabled;
    public final String createdAt;
    public final String lastLoginAt;

    public UserInfo (User user) {
        id = user.id;
        username = user.username;
        displayName = user.displayName;
        admin = user.admin != 0;
        enabled = user.enabled != 0;
        createdAt = user.createdAt;
        lastLoginAt = user.lastLoginAt;
    }

    public static UserInfo of (User user) {
        return user == null ? null : new UserInfo (user);
    }
}
