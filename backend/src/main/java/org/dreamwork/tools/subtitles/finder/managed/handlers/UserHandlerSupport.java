package org.dreamwork.tools.subtitles.finder.managed.handlers;

import jakarta.annotation.Resource;
import org.dreamwork.dsi.embedded.httpd.support.WebHandlerException;
import org.dreamwork.dsi.embedded.httpd.support.WebJsonResult;
import org.dreamwork.tools.subtitles.finder.managed.services.UserService;
import org.dreamwork.tools.subtitles.finder.model.UserInfo;
import org.dreamwork.tools.subtitles.finder.model.database.User;
import org.dreamwork.util.StringUtil;

/**
 * Web UI 与 API handler 共用的用户管理逻辑，两者只在登录态的存取方式上不同。
 */
public abstract class UserHandlerSupport {
    @Resource
    protected UserService service;

    protected User requireUser (String userId) throws WebHandlerException {
        User user = service.getById (userId);
        if (user == null || user.enabled == 0) {
            throw new WebHandlerException ("not logged in", 401, 401);
        }
        return user;
    }

    protected WebJsonResult list (User current) throws WebHandlerException {
        requireAdmin (current);
        return new WebJsonResult (0, "success", service.listUsers ().stream ().map (UserInfo::of).toList ());
    }

    protected WebJsonResult create (User current, String username, String password, String displayName,
                                    String admin, String enabled) throws WebHandlerException {
        requireAdmin (current);
        try {
            User user = service.createUser (username, password, displayName,
                    flag (admin, false), flag (enabled, true));
            return new WebJsonResult (0, "success", UserInfo.of (user));
        } catch (IllegalArgumentException ex) {
            throw new WebHandlerException (ex.getMessage (), 400, 400);
        }
    }

    protected WebJsonResult update (User current, String id, String displayName, String admin, String enabled)
            throws WebHandlerException {
        requireAdmin (current);
        try {
            User user = service.updateUser (id, displayName, nullableFlag (admin), nullableFlag (enabled));
            return new WebJsonResult (0, "success", UserInfo.of (user));
        } catch (IllegalArgumentException ex) {
            throw new WebHandlerException (ex.getMessage (), 404, 404);
        }
    }

    protected WebJsonResult delete (User current, String id) throws WebHandlerException {
        requireAdmin (current);
        if (StringUtil.isNotEmpty (id) && id.trim ().equals (current.id)) {
            throw new WebHandlerException ("cannot delete current user", 400, 400);
        }
        try {
            service.deleteUser (id);
            return new WebJsonResult ();
        } catch (IllegalArgumentException ex) {
            throw new WebHandlerException (ex.getMessage (), 404, 404);
        }
    }

    protected WebJsonResult changePassword (User current, String currentPassword, String newPassword)
            throws WebHandlerException {
        try {
            service.changePassword (current.id, currentPassword, newPassword);
            return new WebJsonResult ();
        } catch (IllegalArgumentException ex) {
            throw new WebHandlerException (ex.getMessage (), 400, 400);
        }
    }

    protected static void requireAdmin (User user) throws WebHandlerException {
        if (user.admin == 0) {
            throw new WebHandlerException ("admin required", 403, 403);
        }
    }

    private static boolean flag (String value, boolean defaultValue) {
        return StringUtil.isEmpty (value) ? defaultValue : Boolean.parseBoolean (value.trim ());
    }

    private static Integer nullableFlag (String value) {
        return StringUtil.isEmpty (value) ? null : (Boolean.parseBoolean (value.trim ()) ? 1 : 0);
    }
}
