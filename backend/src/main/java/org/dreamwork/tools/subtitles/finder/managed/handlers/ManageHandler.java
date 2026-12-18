package org.dreamwork.tools.subtitles.finder.managed.handlers;

import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpSession;
import org.dreamwork.dsi.embedded.httpd.annotation.*;
import org.dreamwork.dsi.embedded.httpd.support.WebHandlerException;
import org.dreamwork.dsi.embedded.httpd.support.WebJsonResult;
import org.dreamwork.tools.subtitles.finder.managed.services.CronScheduler;
import org.dreamwork.tools.subtitles.finder.managed.services.DatabaseService;
import org.dreamwork.tools.subtitles.finder.managed.services.MediaDirectoryService;
import org.dreamwork.tools.subtitles.finder.managed.services.MovieScannerService;
import org.dreamwork.tools.subtitles.finder.managed.services.UserService;
import org.dreamwork.tools.subtitles.finder.model.DirectoryListing;
import org.dreamwork.tools.subtitles.finder.model.database.MovieRepository;
import org.dreamwork.tools.subtitles.finder.model.database.SystemConfig;
import org.dreamwork.tools.subtitles.finder.model.database.User;
import org.dreamwork.util.StringUtil;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

@Resource
@AWebHandler ("/manage")
public class ManageHandler {
    private static final Set<String> KNOWN_SYSTEM_CONFIG_KEYS = Set.of (
            "scanner.task.cron", // cron 表达式
            "assrt.token" // ASSRT API Token
    );
    @Resource
    private DatabaseService service;

    @Resource
    private MovieScannerService scanner;

    @Resource
    private UserService userService;

    @Resource
    private MediaDirectoryService directoryService;

    @AWebMapping ("/configs")
    public WebJsonResult getSystemConfigs (HttpSession session) throws WebHandlerException {
        requireLogin (session);
        return new WebJsonResult (0, "success", service.getSystemConfigs ());
    }

    @AWebMapping ("/fs/roots")
    public WebJsonResult listMediaRoots (HttpSession session) throws WebHandlerException {
        requireLogin (session);
        return new WebJsonResult (0, "success", directoryService.getRoots ());
    }

    @AWebMapping ("/fs/list")
    public WebJsonResult listMediaDirectories (@AFormItem ("path") String path,
                                               HttpSession session) throws WebHandlerException {
        requireLogin (session);
        try {
            DirectoryListing listing = directoryService.list (path);
            return new WebJsonResult (0, "success", listing);
        } catch (MediaDirectoryService.DirectoryException ex) {
            throw new WebHandlerException (ex.getMessage (), ex.getStatus (), ex.getStatus ());
        }
    }

    @AWebMapping ("/repositories")
    public WebJsonResult getMovieRepositories () {
        return new WebJsonResult (0, "success", service.getMovieRepositories ());
    }

    @AWebMapping ("/repository/${id}/movies")
    public WebJsonResult listRepositoryMovies (@APathVariable ("id") String id) throws WebHandlerException {
        if (StringUtil.isEmpty (id)) {
            throw new WebHandlerException ("id is missing", 400, 400);
        }
        id = id.trim ();
        if (!service.exists (MovieRepository.class, id)) {
            throw new WebHandlerException ("repository not found: " + id, 404, 404);
        }
        try {
            return new WebJsonResult (0, "success", scanner.listMovies (id));
        } catch (IOException ex) {
            throw new WebHandlerException ("failed to scan repository: " + ex.getMessage (), 500, 500);
        }
    }

    @AWebMapping (value = "/config/update", method = "PUT")
    public WebJsonResult updateSystemConfig (@AFormItem ("key") String key,
                                             @AFormItem ("value") String value,
                                             HttpSession session) throws WebHandlerException {
        requireLogin (session);
        if (StringUtil.isEmpty (key)) {
            throw new WebHandlerException ("key is missing", 400, 400);
        }
        key = key.trim ();
        if (!KNOWN_SYSTEM_CONFIG_KEYS.contains (key)) {
            throw new WebHandlerException ("unknown key: " + key, 400, 400);
        }
        if ("assrt.token".equals (key)) {
            if (StringUtil.isEmpty (value) || value.trim ().isEmpty ()) {
                throw new WebHandlerException ("assrt.token is missing", 400, 400);
            }
            value = value.trim ();
        }
        try {
            SystemConfig sc = service.getByPK (SystemConfig.class, key);
            if (sc == null) {
                throw new WebHandlerException ("config not found: " + key, 404, 404);
            }
            boolean cronChanged = "scanner.task.cron".equals (key);
            if (cronChanged) {
                try {
                    CronScheduler.validateCron (value);
                } catch (IllegalArgumentException ex) {
                    throw new WebHandlerException (ex.getMessage (), 400, 400);
                }
            }
            sc.value = value;
            service.update (sc);
            if (cronChanged) {
                try {
                    scanner.reschedule (value);
                } catch (IllegalArgumentException ex) {
                    throw new WebHandlerException (ex.getMessage (), 400, 400);
                }
            }
            return new WebJsonResult ();
        } catch (WebHandlerException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new WebHandlerException (ex.getMessage (), 500, 500);
        }
    }

    @AWebMapping (value = "/repository", method = "POST")
    public WebJsonResult createMovieRepository (@ARequestBody MovieRepository repository) throws WebHandlerException {
        if (repository == null) {
            throw new WebHandlerException ("repository is missing", 400, 400);
        }
        validateRepository (repository, false);

        if (StringUtil.isEmpty (repository.id)) {
            repository.id = StringUtil.uuid ();
        } else if (service.exists (MovieRepository.class, repository.id)) {
            throw new WebHandlerException ("repository already exists: " + repository.id, 409, 409);
        }

        try {
            service.save (repository);
        } catch (Exception ex) {
            throw new WebHandlerException ("failed to create repository: " + ex.getMessage (), 500, 500);
        }
        return new WebJsonResult (0, "success", repository);
    }

    @AWebMapping (value = "/repository", method = "PUT")
    public WebJsonResult updateMovieRepository (@ARequestBody MovieRepository repository) throws WebHandlerException {
        if (repository == null) {
            throw new WebHandlerException ("repository is missing", 400, 400);
        }
        validateRepository (repository, true);

        if (!service.exists (MovieRepository.class, repository.id)) {
            throw new WebHandlerException ("repository not found: " + repository.id, 404, 404);
        }

        try {
            service.update (repository);
        } catch (Exception ex) {
            throw new WebHandlerException ("failed to update repository: " + ex.getMessage (), 500, 500);
        }
        return new WebJsonResult ();
    }

    @AWebMapping (value = "/repository/${id}", method = "DELETE")
    public WebJsonResult deleteMovieRepository (@APathVariable ("id") String id) throws WebHandlerException {
        if (StringUtil.isEmpty (id)) {
            throw new WebHandlerException ("id is missing", 400, 400);
        }
        id = id.trim ();
        if (!service.exists (MovieRepository.class, id)) {
            throw new WebHandlerException ("repository not found: " + id, 404, 404);
        }

        try {
            service.delete (MovieRepository.class, id);
        } catch (Exception ex) {
            throw new WebHandlerException ("failed to delete repository: " + ex.getMessage (), 500, 500);
        }
        return new WebJsonResult ();
    }

    @AWebMapping (value = "/subtitle/download", method = "POST")
    public WebJsonResult downloadSubtitle (@AFormItem ("repositoryId") String repositoryId,
                                           @AFormItem ("moviePath") String moviePath) throws WebHandlerException {
        if (StringUtil.isEmpty (repositoryId)) {
            throw new WebHandlerException ("repositoryId is missing", 400, 400);
        }
        if (StringUtil.isEmpty (moviePath)) {
            throw new WebHandlerException ("moviePath is missing", 400, 400);
        }
        repositoryId = repositoryId.trim ();
        moviePath = moviePath.trim ();
        if (!service.exists (MovieRepository.class, repositoryId)) {
            throw new WebHandlerException ("repository not found: " + repositoryId, 404, 404);
        }

        try {
            List<Path> saved = scanner.forceDownload (repositoryId, moviePath);
            List<String> paths = saved.stream ()
                    .map (path -> path.toAbsolutePath ().normalize ().toString ())
                    .toList ();
            return new WebJsonResult (0, "success", paths);
        } catch (IOException ex) {
            throw new WebHandlerException ("failed to download subtitle: " + ex.getMessage (), 500, 500);
        }
    }

    private User requireLogin (HttpSession session) throws WebHandlerException {
        if (session == null) {
            throw new WebHandlerException ("not logged in", 401, 401);
        }
        String userId = (String) session.getAttribute (UserService.SESSION_USER_ID);
        User user = userService.getById (userId);
        if (user == null || user.enabled == 0) {
            throw new WebHandlerException ("not logged in", 401, 401);
        }
        return user;
    }

    private void validateRepository (MovieRepository repository, boolean requireId) throws WebHandlerException {
        if (!StringUtil.isEmpty (repository.id)) {
            repository.id = repository.id.trim ();
        } else if (requireId) {
            throw new WebHandlerException ("id is missing", 400, 400);
        }
        if (StringUtil.isEmpty (repository.name)) {
            throw new WebHandlerException ("name is missing", 400, 400);
        }
        repository.name = repository.name.trim ();
        if (!StringUtil.isEmpty (repository.location)) {
            repository.location = repository.location.trim ();
        }

        if (StringUtil.isEmpty (repository.type)) {
            repository.type = MovieRepository.TYPE_MOVIE;
            if (requireId) {
                MovieRepository existing = service.getByPK (MovieRepository.class, repository.id);
                if (existing != null && !StringUtil.isEmpty (existing.type)) {
                    repository.type = existing.type;
                }
            }
        } else {
            repository.type = repository.type.trim ();
            if (!MovieRepository.TYPE_MOVIE.equals (repository.type)
                    && !MovieRepository.TYPE_TV.equals (repository.type)) {
                throw new WebHandlerException ("invalid repository type: " + repository.type, 400, 400);
            }
        }
    }
}