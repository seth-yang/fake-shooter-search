package org.dreamwork.tools.subtitles.finder.managed.services;

import jakarta.annotation.Resource;
import org.dreamwork.tools.subtitles.finder.model.database.User;
import org.dreamwork.tools.subtitles.finder.util.PasswordHelper;
import org.dreamwork.util.StringUtil;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;

/**
 * 用户管理与认证服务。登录态由调用方保存在 HttpSession 或 ManagedSession 中，
 * 这里只负责根据 id 解析用户，不直接依赖任何 Web 会话类型。
 */
@Resource
public class UserService {
    /** HttpSession / ManagedSession 中保存登录用户 id 的键 */
    public static final String SESSION_USER_ID = "user.id";

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern ("yyyy-MM-dd HH:mm:ss");

    @Resource
    private DatabaseService service;

    public User getById (String id) {
        return StringUtil.isEmpty (id) ? null : service.getByPK (User.class, id.trim ());
    }

    public User getByUsername (String username) {
        if (StringUtil.isEmpty (username)) {
            return null;
        }
        return service.getSqlite ().getSingle (User.class,
                "select * from sys_user where username = ?", username.trim ());
    }

    public List<User> listUsers () {
        List<User> users = service.getSqlite ().get (User.class);
        users.sort (Comparator.comparing (user -> user.username));
        return users;
    }

    /**
     * 校验用户名密码；成功时更新 last_login_at，失败返回 null。
     */
    public User authenticate (String username, String password) {
        User user = getByUsername (username);
        if (user == null || user.enabled == 0 || !PasswordHelper.matches (password, user.passwordHash)) {
            return null;
        }
        user.lastLoginAt = now ();
        service.update (user);
        return user;
    }

    public User createUser (String username, String password, String displayName, boolean admin, boolean enabled) {
        String name = normalizeUsername (username);
        String secret = requirePassword (password);
        if (getByUsername (name) != null) {
            throw new IllegalArgumentException ("username already exists: " + name);
        }

        User user = new User ();
        user.id = StringUtil.uuid ();
        user.username = name;
        user.passwordHash = PasswordHelper.hash (secret);
        user.displayName = normalizeDisplayName (displayName);
        user.admin = admin ? 1 : 0;
        user.enabled = enabled ? 1 : 0;
        user.createdAt = now ();
        service.save (user);
        return user;
    }

    public User updateUser (String id, String displayName, Integer enabled, Integer admin) {
        User user = requireUserById (id);
        if (displayName != null) {
            user.displayName = normalizeDisplayName (displayName);
        }
        if (enabled != null) {
            user.enabled = enabled == 0 ? 0 : 1;
        }
        if (admin != null) {
            user.admin = admin == 0 ? 0 : 1;
        }
        service.update (user);
        return user;
    }

    public void changePassword (String id, String currentPassword, String newPassword) {
        User user = requireUserById (id);
        if (!PasswordHelper.matches (currentPassword, user.passwordHash)) {
            throw new IllegalArgumentException ("current password is incorrect");
        }
        user.passwordHash = PasswordHelper.hash (requirePassword (newPassword));
        service.update (user);
    }

    public void deleteUser (String id) {
        requireUserById (id);
        service.delete (User.class, id);
    }

    private User requireUserById (String id) {
        User user = getById (id);
        if (user == null) {
            throw new IllegalArgumentException ("user not found: " + id);
        }
        return user;
    }

    private static String normalizeUsername (String username) {
        if (StringUtil.isEmpty (username)) {
            throw new IllegalArgumentException ("username is missing");
        }
        String name = username.trim ();
        if (name.length () < 3 || name.length () > 64 || name.chars ().anyMatch (Character::isWhitespace)) {
            throw new IllegalArgumentException ("invalid username");
        }
        return name;
    }

    private static String requirePassword (String password) {
        if (StringUtil.isEmpty (password) || password.length () < 6) {
            throw new IllegalArgumentException ("password must be at least 6 characters");
        }
        return password;
    }

    private static String normalizeDisplayName (String displayName) {
        return StringUtil.isEmpty (displayName) ? null : displayName.trim ();
    }

    private static String now () {
        return LocalDateTime.now ().format (DATE_TIME);
    }
}
