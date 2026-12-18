package org.dreamwork.tools.subtitles.finder.managed.handlers;

import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpSession;
import org.dreamwork.dsi.embedded.httpd.annotation.AFormItem;
import org.dreamwork.dsi.embedded.httpd.annotation.APathVariable;
import org.dreamwork.dsi.embedded.httpd.annotation.AWebHandler;
import org.dreamwork.dsi.embedded.httpd.annotation.AWebMapping;
import org.dreamwork.dsi.embedded.httpd.support.WebHandlerException;
import org.dreamwork.dsi.embedded.httpd.support.WebJsonResult;
import org.dreamwork.tools.subtitles.finder.managed.services.UserService;
import org.dreamwork.tools.subtitles.finder.model.UserInfo;
import org.dreamwork.tools.subtitles.finder.model.database.User;

/**
 * Web UI 使用的用户接口，登录态保存在 HttpSession（JSESSIONID cookie）中。
 */
@Resource
@AWebHandler ("/user")
public class WebUserHandler extends UserHandlerSupport {
    @AWebMapping (value = "/login", method = "POST")
    public WebJsonResult login (@AFormItem ("username") String username,
                                @AFormItem ("password") String password,
                                HttpSession session) throws WebHandlerException {
        User user = service.authenticate (username, password);
        if (user == null) {
            throw new WebHandlerException ("invalid username or password", 401, 401);
        }
        session.setAttribute (UserService.SESSION_USER_ID, user.id);
        return new WebJsonResult (0, "success", UserInfo.of (user));
    }

    @AWebMapping (value = "/logout", method = "POST")
    public WebJsonResult logout (HttpSession session) {
        session.invalidate ();
        return new WebJsonResult ();
    }

    @AWebMapping ("/current")
    public WebJsonResult current (HttpSession session) throws WebHandlerException {
        String userId = (String) session.getAttribute (UserService.SESSION_USER_ID);
        return new WebJsonResult (0, "success", UserInfo.of (requireUser (userId)));
    }

    @AWebMapping ("/list")
    public WebJsonResult listUsers (HttpSession session) throws WebHandlerException {
        return list (requireSessionUser (session));
    }

    @AWebMapping (value = "/create", method = "POST")
    public WebJsonResult createUser (@AFormItem ("username") String username,
                                     @AFormItem ("password") String password,
                                     @AFormItem ("displayName") String displayName,
                                     @AFormItem ("admin") String admin,
                                     @AFormItem ("enabled") String enabled,
                                     HttpSession session) throws WebHandlerException {
        return create (requireSessionUser (session), username, password, displayName, admin, enabled);
    }

    @AWebMapping (value = "/update/${id}", method = "PUT")
    public WebJsonResult updateUser (@APathVariable ("id") String id,
                                     @AFormItem ("displayName") String displayName,
                                     @AFormItem ("admin") String admin,
                                     @AFormItem ("enabled") String enabled,
                                     HttpSession session) throws WebHandlerException {
        return update (requireSessionUser (session), id, displayName, admin, enabled);
    }

    @AWebMapping (value = "/delete/${id}", method = "DELETE")
    public WebJsonResult deleteUser (@APathVariable ("id") String id,
                                     HttpSession session) throws WebHandlerException {
        return delete (requireSessionUser (session), id);
    }

    @AWebMapping (value = "/password", method = "POST")
    public WebJsonResult changePassword (@AFormItem ("currentPassword") String currentPassword,
                                         @AFormItem ("newPassword") String newPassword,
                                         HttpSession session) throws WebHandlerException {
        return changePassword (requireSessionUser (session), currentPassword, newPassword);
    }

    private User requireSessionUser (HttpSession session) throws WebHandlerException {
        return requireUser ((String) session.getAttribute (UserService.SESSION_USER_ID));
    }
}
