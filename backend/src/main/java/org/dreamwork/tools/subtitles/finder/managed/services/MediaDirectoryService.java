package org.dreamwork.tools.subtitles.finder.managed.services;

import jakarta.annotation.Resource;
import org.dreamwork.tools.subtitles.finder.model.DirectoryListing;
import org.dreamwork.util.StringUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;

/**
 * 浏览后端服务所在机器的文件系统目录，供 Web UI 选择媒体仓库路径。
 *
 * <p>默认允许浏览当前操作系统的根目录（Windows 为各盘符，Unix 为 {@code /}）。
 * 可通过系统属性 {@code media.roots} 或环境变量 {@code MEDIA_ROOTS} 指定允许浏览的根目录，
 * 多个目录用英文逗号分隔；配置后只能浏览这些根目录下的目录，适合 Docker 部署限制可见范围。</p>
 */
@Resource
public class MediaDirectoryService {
    public static final String ROOTS_PROPERTY = "media.roots";
    public static final String ROOTS_ENV = "MEDIA_ROOTS";

    private static final Logger logger = LoggerFactory.getLogger (MediaDirectoryService.class);

    public List<DirectoryListing.Item> getRoots () {
        List<DirectoryListing.Item> result = new ArrayList<> ();
        for (Path root : resolveRoots ()) {
            String path = root.toString ();
            result.add (new DirectoryListing.Item (path, path));
        }
        return result;
    }

    public DirectoryListing list (String requestedPath) throws DirectoryException {
        List<Path> roots = resolveRoots ();
        if (roots.isEmpty ()) {
            throw new DirectoryException ("no browsable directories available", 404);
        }

        Path target;
        if (StringUtil.isEmpty (requestedPath)) {
            target = roots.getFirst ();
        } else {
            try {
                target = Paths.get (requestedPath.trim ()).toAbsolutePath ().normalize ();
            } catch (InvalidPathException ex) {
                throw new DirectoryException ("invalid directory path: " + requestedPath, 400, ex);
            }
        }

        Path allowedRoot = findRoot (target, roots);
        if (allowedRoot == null) {
            throw new DirectoryException ("directory is outside allowed media roots: " + target, 403);
        }
        if (!Files.exists (target)) {
            throw new DirectoryException ("directory not found: " + target, 404);
        }

        Path realTarget;
        Path realRoot;
        try {
            realTarget = target.toRealPath ();
            realRoot = allowedRoot.toRealPath ();
        } catch (IOException ex) {
            throw new DirectoryException ("cannot access directory: " + target + " (" + ex.getMessage () + ")", 403, ex);
        }
        if (!realTarget.startsWith (realRoot)) {
            throw new DirectoryException ("directory is outside allowed media roots: " + target, 403);
        }
        if (!Files.isDirectory (realTarget)) {
            throw new DirectoryException ("not a directory: " + target, 400);
        }

        List<DirectoryListing.Item> children = new ArrayList<> ();
        try (Stream<Path> stream = Files.list (target)) {
            stream.forEach (child -> {
                try {
                    if (Files.isDirectory (child)) {
                        String name = child.getFileName () == null
                                ? child.toString ()
                                : child.getFileName ().toString ();
                        children.add (new DirectoryListing.Item (
                                name, child.toAbsolutePath ().normalize ().toString ()));
                    }
                } catch (SecurityException ignored) {
                    // 单个目录无权限时忽略，继续展示其他目录
                }
            });
        } catch (AccessDeniedException ex) {
            throw new DirectoryException ("permission denied: " + target, 403, ex);
        } catch (IOException ex) {
            throw new DirectoryException ("cannot list directory: " + target + " (" + ex.getMessage () + ")", 500, ex);
        }
        children.sort (Comparator
                .comparing ((DirectoryListing.Item item) -> item.name.toLowerCase (Locale.ROOT))
                .thenComparing (item -> item.name));

        String parent = null;
        Path parentPath = target.getParent ();
        if (parentPath != null && parentPath.startsWith (allowedRoot)) {
            parent = parentPath.toString ();
        }
        boolean writable = Files.isWritable (realTarget);
        return new DirectoryListing (target.toString (), parent, writable, children);
    }

    private List<Path> resolveRoots () {
        Set<Path> roots = new LinkedHashSet<> ();
        String configured = System.getProperty (ROOTS_PROPERTY);
        if (StringUtil.isEmpty (configured)) {
            configured = System.getenv (ROOTS_ENV);
        }
        if (!StringUtil.isEmpty (configured)) {
            for (String part : configured.split (",")) {
                if (StringUtil.isEmpty (part) || part.isBlank ()) {
                    continue;
                }
                try {
                    Path root = Paths.get (part.trim ()).toAbsolutePath ().normalize ();
                    if (Files.isDirectory (root)) {
                        roots.add (root);
                    } else {
                        logger.warn ("configured media root is not a directory: {}", root);
                    }
                } catch (InvalidPathException ex) {
                    logger.warn ("invalid media root [{}]: {}", part, ex.getMessage ());
                }
            }
            // 显式配置了 media.roots 时不再回退到整机根目录，避免 Docker 下越权浏览
            return new ArrayList<> (roots);
        }

        File[] systemRoots = File.listRoots ();
        if (systemRoots != null) {
            for (File root : systemRoots) {
                try {
                    Path path = root.toPath ().toAbsolutePath ().normalize ();
                    if (Files.isDirectory (path)) {
                        roots.add (path);
                    }
                } catch (Exception ignored) {
                    // 忽略不可访问的驱动器
                }
            }
        }
        return new ArrayList<> (roots);
    }

    private static Path findRoot (Path target, List<Path> roots) {
        for (Path root : roots) {
            if (target.startsWith (root)) {
                return root;
            }
        }
        return null;
    }

    public static class DirectoryException extends Exception {
        private final int status;

        public DirectoryException (String message, int status) {
            super (message);
            this.status = status;
        }

        public DirectoryException (String message, int status, Throwable cause) {
            super (message, cause);
            this.status = status;
        }

        public int getStatus () {
            return status;
        }
    }
}
