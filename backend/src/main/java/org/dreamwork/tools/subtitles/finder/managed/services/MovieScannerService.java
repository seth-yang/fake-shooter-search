package org.dreamwork.tools.subtitles.finder.managed.services;

import com.github.junrar.Archive;
import com.github.junrar.exception.RarException;
import com.github.junrar.rarfile.FileHeader;
import jakarta.annotation.Resource;
import org.dreamwork.injection.IInjectResolvedProcessor;
import org.dreamwork.injection.IObjectContext;
import org.dreamwork.tools.subtitles.finder.assrt.Lang;
import org.dreamwork.tools.subtitles.finder.assrt.SearchResponse;
import org.dreamwork.tools.subtitles.finder.assrt.Sub;
import org.dreamwork.tools.subtitles.finder.model.MovieFileInfo;
import org.dreamwork.tools.subtitles.finder.model.database.MovieRepository;
import org.dreamwork.tools.subtitles.finder.model.database.SubtitleDownloadLog;
import org.dreamwork.util.JsonHelper;
import org.dreamwork.util.StringUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * 定时扫描电影资源目录并下载匹配字幕。
 */
@Resource
public class MovieScannerService implements IInjectResolvedProcessor {
    private static final Logger logger = LoggerFactory.getLogger (MovieScannerService.class);

    private static final String CRON_KEY = "scanner.task.cron";
    private static final String FALLBACK_ROOT = "../downloaded";
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern ("yyyy-MM-dd HH:mm:ss");

    private static final Set<String> VIDEO_EXTENSIONS = Set.of (
            ".mp4", ".mov", ".mkv", ".avi", ".wmv", ".flv", ".m4v", ".mpg", ".mpeg",
            ".3gp", ".webm", ".vob", ".rmvb", ".rm", ".ts", ".m2ts", ".mts", ".divx",
            ".asf", ".f4v", ".ogv", ".mk3d", ".qt", ".mxf", ".dv"
    );

    /** 字幕扩展名，顺序即格式优先级：srt > ass > ssa > vtt > sub > idx > smi > sbv > ttml > sup。 */
    private static final List<String> SUBTITLE_EXTENSIONS = List.of (
            ".srt", ".ass", ".ssa", ".vtt", ".sub", ".idx", ".smi", ".sbv", ".ttml", ".sup"
    );

    private static final List<String> PREFERRED_EXTENSIONS = SUBTITLE_EXTENSIONS;

    private static final Pattern BRACKET_GROUP = Pattern.compile (
            "\\[([^\\]]*)\\]|【([^】]*)】|\\(([^\\)]*)\\)|（([^）]*)）");

    private static final Pattern SITE_OR_AD = Pattern.compile (
            "(?i)(?:https?://|www\\.|电影天堂|迅雷|磁力|种子|下载|网址|论坛|字幕组|压制组|"
            + "(?:[a-z0-9-]+\\.)+(?:com|net|org|cn|tv|cc|me|io|xyz|top|vip|info|biz|la|tw|hk|ru|club|site|online|mx|co|uk|jp|kr|de|fr|pw|ink)(?![a-z0-9]))");

    private static final Pattern URL_NOISE = Pattern.compile (
            "(?i)(?:https?://[a-z0-9._~:/?#\\[\\]@!$&'*+,;=%-]+|"
            + "(?:www\\.)?(?:[a-z0-9-]+\\.)+(?:com|net|org|cn|tv|cc|me|io|xyz|top|vip|info|biz|la|tw|hk|ru|club|site|online|mx|co|uk|jp|kr|de|fr|pw|ink)"
            + "(?:/[a-z0-9._~:/?#\\[\\]@!$&'*+,;=%-]*)?)(?![a-z0-9])");

    private static final Pattern AD_WORD_NOISE = Pattern.compile ("(?i)电影天堂|迅雷|网址|字幕组|压制组");

    /** 常见画质、片源、编码、音轨、版本标签；命中后从该标签开始截断。 */
    private static final Pattern ENGLISH_NOISE = Pattern.compile (
            "(?i)(?:^|[._\\-\\s\\[\\(（【])"
            + "(?:2160p|1080p|1080i|720p|576p|480p|4k|8k|uhd|fhd|hd\\d{3,4}p?|hdr10|hdr|dolby|"
            + "bluray|blu-ray|bdrip|brrip|web-dl|webrip|hdtv|hdrip|dvdrip|dvdscr|hdcam|camrip|"
            + "x\\.?264|x\\.?265|h\\.?264|h\\.?265|hevc|avc|xvid|divx|10bit|8bit|"
            + "aac|ac3|eac3|dts(?:-hd)?|truehd|atmos|ddp5\\.?1|dd5\\.?1|ddp|flac|opus|"
            + "7\\.1|5\\.1|2\\.0|"
            + "extended|unrated|remastered|theatrical|uncut|imax|directors\\.cut|remux|"
            + "bd|hd|dvd"
            + ")"
            + "(?=$|[._\\-\\s\\]\\)）】]|[一-鿿])");

    /** 常见中文字幕、配音、画质、版本标签。 */
    private static final Pattern CHINESE_NOISE = Pattern.compile (
            "中英双字|中英字幕|中文字幕|双语字幕|简繁字幕|简体中字|繁体中字|中字|双字|简体|繁体|"
            + "国语|粤语|英语|中英|字幕|高清|超清|蓝光原盘|蓝光|原盘|"
            + "加长版|未删减版|未删减|导演剪辑版|完整版|修复版|抢先版|枪版");

    private static final Pattern DUPLICATE_YEAR = Pattern.compile (
            "(?i)^(.*(?:19|20)\\d{2})[._\\-\\s]+(?:19|20)\\d{2}$");

    private static final Pattern TRAILING_RELEASE_GROUP = Pattern.compile (
            "(?i)^(.*(?:19|20)\\d{2})-[a-z0-9]{2,12}$");

    /** 文件名开头的中文片名（含常见中英文标点），用于从双语文件名中提取中文标题。 */
    private static final Pattern LEADING_CJK_TITLE = Pattern.compile (
            "^[\\s\\u4e00-\\u9fff·・：:，,、！？!?（）()《》\\-—–_.0-9]+");

    private static final Pattern TITLE_EDGE_TRIM = Pattern.compile (
            "^[\\s._\\-:：·・，,、]+|[\\s._\\-:：·・，,、]+$");

    private static final Pattern SEARCH_TITLE_SEPARATORS = Pattern.compile ("[._]+");

    private static final Pattern TRAILING_YEAR = Pattern.compile (
            "(?:[._\\-\\s]+)(?:19|20)\\d{2}$");

    private static final Pattern EDGE_SEPARATORS = Pattern.compile (
            "^[._\\-\\s\\[\\]()（）【】]+|[._\\-\\s\\[\\]()（）【】]+$");

    /** 无法从文件名或 ASSRT 返回识别语言时的最低优先级。 */
    private static final int UNKNOWN_LANGUAGE = 5;

    /** 无法识别字幕格式时的最低优先级。 */
    private static final int UNKNOWN_FORMAT = 100;

    private static final HttpClient DOWNLOAD_CLIENT = HttpClient.newBuilder ()
            .connectTimeout (Duration.ofSeconds (10))
            .followRedirects (HttpClient.Redirect.NORMAL)
            .build ();

    @Resource
    private DatabaseService db;

    @Resource
    private AssrtFinder finder;

    @Resource
    private CronScheduler scheduler;

    private final AtomicBoolean running = new AtomicBoolean (false);
    private volatile String scheduledTaskId;

    @Override
    public void perform (IObjectContext context) {
        String cron = db.getSystemConfigValue (CRON_KEY);
        if (StringUtil.isEmpty (cron)) {
            logger.warn ("system config [{}] is empty, movie scanner is not scheduled", CRON_KEY);
            return;
        }
        try {
            reschedule (cron);
        } catch (RuntimeException ex) {
            logger.error ("cannot schedule movie scanner with cron [{}]", cron, ex);
        }
    }

    /**
     * 使用新的 cron 表达式重新安排扫描任务。新表达式非法时保留原计划任务。
     *
     * @param cron Quartz cron 表达式；为空时取消当前计划任务
     */
    public synchronized void reschedule (String cron) {
        if (StringUtil.isEmpty (cron)) {
            if (scheduledTaskId != null) {
                scheduler.cancel (scheduledTaskId);
                scheduledTaskId = null;
                logger.info ("movie scanner unscheduled");
            }
            return;
        }
        String newTaskId = scheduler.schedule (cron, this::scan);
        if (scheduledTaskId != null) {
            scheduler.cancel (scheduledTaskId);
        }
        scheduledTaskId = newTaskId;
        logger.info ("movie scanner scheduled, cron = {}", cron);
    }

    /**
     * 执行一次扫描。重复触发时直接跳过，避免并发下载同一资源。
     */
    public void scan (LocalTime at) {
        if (!running.compareAndSet (false, true)) {
            logger.warn ("previous scan is still running, skip this trigger");
            return;
        }
        try {
            for (MovieRepository repository : db.getMovieRepositories ()) {
                scanRepository (repository);
            }
        } catch (Exception ex) {
            logger.error ("movie scan failed", ex);
        } finally {
            running.set (false);
        }
    }

    /**
     * 强制重新下载指定影片的字幕：成功时覆盖已有字幕，失败时保留已有文件不动。
     *
     * @param repositoryId 仓库 ID
     * @param moviePath    影片相对于 repository.location 的路径
     * @return 字幕文件实际保存路径列表（剧集多集字幕包会展开为多个文件）
     * @throws IOException 仓库、影片不存在或下载失败
     */
    public List<Path> forceDownload (String repositoryId, String moviePath) throws IOException {
        MovieRepository repository = db.getByPK (MovieRepository.class, repositoryId);
        if (repository == null) {
            throw new IOException ("repository not found: " + repositoryId);
        }
        if (StringUtil.isEmpty (repository.location)) {
            throw new IOException ("repository location is empty: " + repositoryId);
        }
        Path root;
        try {
            root = Paths.get (repository.location.trim ()).toAbsolutePath ().normalize ();
        } catch (InvalidPathException ex) {
            throw new IOException ("invalid repository location: " + repository.location, ex);
        }
        Path video;
        try {
            video = root.resolve (moviePath.trim ()).normalize ();
        } catch (InvalidPathException ex) {
            throw new IOException ("invalid movie path: " + moviePath, ex);
        }
        if (!video.startsWith (root)) {
            throw new IOException ("movie path is outside repository: " + moviePath);
        }
        if (!Files.isRegularFile (video)) {
            throw new IOException ("movie not found: " + moviePath);
        }
        return process (repository, root, video, true);
    }

    /**
     * 递归扫描仓库目录下的所有视频文件。
     *
     * @param repositoryId 仓库 ID
     * @return 视频文件列表，按相对路径排序
     * @throws IOException 仓库不存在或目录不可访问
     */
    public List<MovieFileInfo> listMovies (String repositoryId) throws IOException {
        MovieRepository repository = db.getByPK (MovieRepository.class, repositoryId);
        if (repository == null) {
            throw new IOException ("repository not found: " + repositoryId);
        }
        if (StringUtil.isEmpty (repository.location)) {
            throw new IOException ("repository location is empty: " + repositoryId);
        }
        Path root;
        try {
            root = Paths.get (repository.location.trim ()).toAbsolutePath ().normalize ();
        } catch (InvalidPathException ex) {
            throw new IOException ("invalid repository location: " + repository.location, ex);
        }
        if (!Files.isDirectory (root)) {
            throw new IOException ("repository location is not a directory: " + repository.location);
        }

        List<MovieFileInfo> movies = new ArrayList<> ();
        try (Stream<Path> paths = Files.walk (root)) {
            paths.filter (Files::isRegularFile)
                    .filter (MovieScannerService::isVideo)
                    .forEach (path -> {
                        try {
                            String relative = relativePath (root, path);
                            String fileName = path.getFileName ().toString ();
                            boolean hasSubtitle = hasSiblingSubtitle (path.getParent (),
                                    stripExtension (fileName));
                            movies.add (new MovieFileInfo (relative, fileName, Files.size (path), hasSubtitle));
                        } catch (IOException ignored) {
                            // 单个文件读取失败时忽略，不影响其他文件
                        }
                    });
        }
        movies.sort (Comparator.comparing (movie -> movie.path.toLowerCase (Locale.ROOT)));
        return movies;
    }

    private static boolean hasSiblingSubtitle (Path directory, String baseName) {
        if (directory == null) {
            return false;
        }
        String prefix = baseName.toLowerCase (Locale.ROOT) + ".";
        try (Stream<Path> siblings = Files.list (directory)) {
            return siblings.filter (Files::isRegularFile)
                    .map (path -> path.getFileName ().toString ().toLowerCase (Locale.ROOT))
                    .anyMatch (name -> name.startsWith (prefix) && isSubtitleFile (name));
        } catch (IOException ex) {
            return false;
        }
    }

    private void scanRepository (MovieRepository repository) {
        if (repository == null || StringUtil.isEmpty (repository.location)) {
            return;
        }
        Path root;
        try {
            root = Paths.get (repository.location.trim ()).toAbsolutePath ().normalize ();
        } catch (InvalidPathException ex) {
            logger.warn ("invalid repository location [{}]: {}", repository.location, ex.getMessage ());
            return;
        }
        if (!Files.isDirectory (root)) {
            logger.warn ("repository location is not a directory: {}", root);
            return;
        }

        try (Stream<Path> paths = Files.walk (root)) {
            paths.filter (Files::isRegularFile)
                    .filter (MovieScannerService::isVideo)
                    .forEach (path -> {
                        try {
                            process (repository, root, path, false);
                        } catch (IOException ex) {
                            // 失败原因已写入日志
                        }
                    });
        } catch (IOException ex) {
            logger.warn ("cannot scan repository [{}]: {}", root, ex.getMessage ());
        }
    }

    private List<Path> process (MovieRepository repository, Path root, Path video, boolean force) throws IOException {
        String moviePath = relativePath (root, video);
        if (!force && db.isDownloaded (repository.id, moviePath)) {
            logger.debug ("already downloaded, skip: {}", video);
            return List.of ();
        }

        String name = stripExtension (video.getFileName ().toString ());
        if (name.length () < 3) {
            throw fail (repository, moviePath, video, "movie name is too short: " + name);
        }
        String searchName = buildSearchName (video);
        if (searchName.length () < 2) {
            searchName = name;
        }
        boolean tv = MovieRepository.TYPE_TV.equals (repository.type);
        if (!force && tv && hasSiblingSubtitle (video.getParent (), name)) {
            logger.debug ("subtitle already exists, skip: {}", video);
            return List.of ();
        }

        try {
            SearchResponse result = searchWithFallback (video, searchName);

            if (logger.isDebugEnabled ()) {
                logger.debug ("result = {}", JsonHelper.toJson (result));
            }

            Sub selected = selectBest (result.subs ());
            if (selected == null) {
                throw fail (repository, moviePath, video, "no subtitle found for " + searchName);
            }

            if (logger.isDebugEnabled ()) {
                logger.debug ("selected = {}", JsonHelper.toJson (selected));
            }
            SearchResponse detail = finder.detail (selected.id ());
            if (logger.isDebugEnabled ()) {
                logger.debug ("detail = {}", JsonHelper.toJson (detail));
            }
            if (detail.subs ().isEmpty ()) {
                throw fail (repository, moviePath, video, "subtitle detail not found: " + selected.id ());
            }
            Sub subtitle = detail.subs ().getFirst ();
            String url = subtitle.url ();
            if (StringUtil.isEmpty (url)) {
                throw fail (repository, moviePath, video, "subtitle download url is missing: " + selected.id ());
            }

            int apiLanguage = languageRank (subtitle.lang () != null ? subtitle.lang () : selected.lang ());
            List<Path> saved;
            try {
                byte[] content = download (url);
                saved = saveSubtitles (repository, video, content, url, fallbackDirectory (root, video), apiLanguage);
            } catch (IOException ex) {
                throw fail (repository, moviePath, video, ex.getMessage ());
            }
            writeLog (repository, moviePath, "success", saved, null);
            logger.info ("subtitle saved for {}: {}", video, saved);
            return saved;
        } catch (IOException ex) {
            throw ex;
        } catch (Exception ex) {
            throw fail (repository, moviePath, video, ex.getMessage ());
        }
    }

    private IOException fail (MovieRepository repository, String moviePath, Path video, String message) {
        logger.warn ("cannot download subtitle for {}: {}", video, message);
        writeLog (repository, moviePath, "fail", null, message);
        return new IOException (message);
    }

    private static Sub selectBest (List<Sub> subs) {
        return subs.stream ()
                .min (Comparator
                        .comparingInt (MovieScannerService::subFormatRank)
                        .thenComparing (Comparator.comparingInt (Sub::voteScore).reversed ()))
                .orElse (null);
    }

    /**
     * 搜索结果字幕格式优先级：srt > ass > ssa > ...；优先看 subtype，其次 filename、filelist。
     */
    private static int subFormatRank (Sub sub) {
        if (sub == null) {
            return UNKNOWN_FORMAT;
        }
        int rank = formatRank (sub.subtype ());
        if (rank < UNKNOWN_FORMAT) {
            return rank;
        }
        rank = formatRank (sub.filename ());
        if (rank < UNKNOWN_FORMAT) {
            return rank;
        }
        if (sub.filelist () != null) {
            int best = UNKNOWN_FORMAT;
            for (var entry : sub.filelist ()) {
                if (entry != null && entry.f () != null) {
                    best = Math.min (best, formatRank (entry.f ()));
                }
            }
            if (best < UNKNOWN_FORMAT) {
                return best;
            }
        }
        return UNKNOWN_FORMAT;
    }

    private static int formatRank (String value) {
        if (StringUtil.isEmpty (value)) {
            return UNKNOWN_FORMAT;
        }
        String lower = value.trim ().toLowerCase (Locale.ROOT);
        for (int i = 0; i < PREFERRED_EXTENSIONS.size (); i++) {
            String extension = PREFERRED_EXTENSIONS.get (i);
            if (lower.endsWith (extension) || lower.equals (extension.substring (1))) {
                return i;
            }
        }
        return UNKNOWN_FORMAT;
    }

    private static byte[] download (String url) throws IOException {
        HttpRequest request = HttpRequest.newBuilder (URI.create (url))
                .timeout (Duration.ofSeconds (60))
                .GET ()
                .build ();
        try {
            HttpResponse<byte[]> response = DOWNLOAD_CLIENT.send (
                    request, HttpResponse.BodyHandlers.ofByteArray ());
            if (response.statusCode () != 200) {
                throw new IOException ("download failed with HTTP " + response.statusCode ());
            }
            return response.body ();
        } catch (InterruptedException ex) {
            Thread.currentThread ().interrupt ();
            throw new IOException ("download interrupted", ex);
        }
    }

    private static List<Path> saveSubtitles (MovieRepository repository, Path video, byte[] content,
                                              String url, Path fallbackDir, int apiLanguage) throws IOException {
        Path primaryDir = video.getParent ();
        boolean tv = MovieRepository.TYPE_TV.equals (repository.type);
        boolean zip = isZip (content);
        boolean rar = !zip && isRar (content);
        if (zip || rar) {
            List<ArchiveSubtitle> entries = zip ? extractZip (content) : extractRar (content);
            if (entries.isEmpty ()) {
                throw new IOException ((zip ? "zip" : "rar") + " package contains no subtitle files");
            }
            // 剧集仓库：压缩包内包含多集字幕时全部保留并展开，不按语言只挑一个
            if (tv && entries.size () > 1) {
                return writeAll (primaryDir, entries, fallbackDir);
            }
            Set<String> names = new LinkedHashSet<> ();
            for (ArchiveSubtitle entry : entries) {
                names.add (entry.name ());
            }
            String preferredName = preferred (names, apiLanguage);
            ArchiveSubtitle chosen = entries.stream ()
                    .filter (entry -> entry.name ().equals (preferredName))
                    .findFirst ()
                    .orElse (entries.getFirst ());
            String fileName = stripExtension (video.getFileName ().toString ()) + extensionOf (chosen.name ());
            return List.of (write (primaryDir, fileName, chosen.content (), fallbackDir));
        }

        String fileName = stripExtension (video.getFileName ().toString ()) + extensionFromUrl (url);
        return List.of (write (primaryDir, fileName, content, fallbackDir));
    }

    private static List<ArchiveSubtitle> extractZip (byte[] content) throws IOException {
        try {
            return extractZip (content, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException ex) {
            // 部分 Windows 压缩包中文文件名使用 GBK 且未设置 UTF-8 标志
            logger.debug ("zip entry name is not valid UTF-8, retry with GB18030: {}", ex.getMessage ());
            try {
                return extractZip (content, Charset.forName ("GB18030"));
            } catch (IllegalArgumentException fallbackEx) {
                throw new IOException ("cannot decode zip entry filename: " + fallbackEx.getMessage (), fallbackEx);
            }
        }
    }

    private static List<ArchiveSubtitle> extractZip (byte[] content, Charset charset) throws IOException {
        List<ArchiveSubtitle> entries = new ArrayList<> ();
        try (ZipInputStream zin = new ZipInputStream (new ByteArrayInputStream (content), charset)) {
            ZipEntry entry;
            while ((entry = zin.getNextEntry ()) != null) {
                if (entry.isDirectory ()) {
                    continue;
                }
                String fileName = simpleName (entry.getName ());
                if (!isSubtitleFile (fileName)) {
                    continue;
                }
                entries.add (new ArchiveSubtitle (fileName, zin.readAllBytes ()));
            }
        }
        return entries;
    }

    private static List<ArchiveSubtitle> extractRar (byte[] content) throws IOException {
        List<ArchiveSubtitle> entries = new ArrayList<> ();
        try (Archive archive = new Archive (new ByteArrayInputStream (content))) {
            if (archive.isEncrypted ()) {
                throw new IOException ("rar package is encrypted");
            }
            for (FileHeader header : archive.getFileHeaders ()) {
                if (header.isDirectory () || header.isEncrypted ()) {
                    continue;
                }
                String fileName = simpleName (header.getFileName ());
                if (!isSubtitleFile (fileName)) {
                    continue;
                }
                ByteArrayOutputStream out = new ByteArrayOutputStream ();
                archive.extractFile (header, out);
                entries.add (new ArchiveSubtitle (fileName, out.toByteArray ()));
            }
        } catch (RarException | RuntimeException ex) {
            throw new IOException ("cannot extract rar package: " + ex.getMessage (), ex);
        }
        return entries;
    }

    private static List<Path> writeAll (Path primaryDir, List<ArchiveSubtitle> entries, Path fallbackDir) throws IOException {
        List<Path> saved = new ArrayList<> ();
        Set<String> usedNames = new HashSet<> ();
        for (ArchiveSubtitle entry : entries) {
            String fileName = uniqueName (entry.name (), usedNames);
            usedNames.add (fileName.toLowerCase (Locale.ROOT));
            saved.add (write (primaryDir, fileName, entry.content (), fallbackDir));
        }
        return saved;
    }

    private static String uniqueName (String fileName, Set<String> usedNames) {
        if (!usedNames.contains (fileName.toLowerCase (Locale.ROOT))) {
            return fileName;
        }
        String base = stripExtension (fileName);
        String extension = extensionOf (fileName);
        int index = 2;
        String candidate;
        do {
            candidate = base + " (" + index + ")" + extension;
            index++;
        } while (usedNames.contains (candidate.toLowerCase (Locale.ROOT)));
        return candidate;
    }

    private record ArchiveSubtitle (String name, byte[] content) {
    }

    private static Path write (Path primaryDir, String fileName, byte[] content, Path fallbackDir) throws IOException {
        try {
            Files.createDirectories (primaryDir);
            if (!Files.isWritable (primaryDir)) {
                throw new AccessDeniedException (primaryDir.toString ());
            }
            return Files.write (primaryDir.resolve (fileName).normalize (), content);
        } catch (IOException | SecurityException ex) {
            try {
                Files.createDirectories (fallbackDir);
                Path target = fallbackDir.resolve (fileName).normalize ();
                Files.write (target, content);
                logger.warn ("primary directory is not writable, subtitle saved to {}: {}", target, ex.getMessage ());
                return target;
            } catch (IOException | SecurityException fallbackEx) {
                throw new IOException ("cannot save subtitle to " + primaryDir + " or " + fallbackDir, fallbackEx);
            }
        }
    }

    private void writeLog (MovieRepository repository, String moviePath, String result, List<Path> paths, String message) {
        try {
            SubtitleDownloadLog log = new SubtitleDownloadLog ();
            log.repositoryId = repository.id;
            log.moviePath = moviePath;
            log.downloadTime = LocalDateTime.now ().format (TIME_FORMATTER);
            log.result = result;
            log.path = paths == null || paths.isEmpty () ? null
                    : paths.stream ()
                    .map (path -> path.toAbsolutePath ().normalize ().toString ())
                    .collect (Collectors.joining ("; "));
            log.message = message;
            db.save (log);
        } catch (Exception ex) {
            logger.error ("cannot write subtitle download log for {}/{}", repository.id, moviePath, ex);
        }
    }

    private static Path fallbackDirectory (Path root, Path video) {
        Path parent = video.getParent ();
        Path relative = parent == null ? Path.of ("") : root.relativize (parent);
        return Paths.get (FALLBACK_ROOT).resolve (relative).normalize ();
    }

    private static String relativePath (Path root, Path path) {
        return root.relativize (path).toString ().replace ('\\', '/');
    }

    private static boolean isVideo (Path path) {
        String name = path.getFileName ().toString ().toLowerCase (Locale.ROOT);
        return VIDEO_EXTENSIONS.stream ().anyMatch (name::endsWith);
    }

    private static boolean isSubtitleFile (String name) {
        String lower = name.toLowerCase (Locale.ROOT);
        return SUBTITLE_EXTENSIONS.stream ().anyMatch (lower::endsWith);
    }

    private static boolean isZip (byte[] content) {
        return content.length >= 4 && content[0] == 'P' && content[1] == 'K'
                && ((content[2] == 3 && content[3] == 4)
                || (content[2] == 5 && content[3] == 6)
                || (content[2] == 7 && content[3] == 8));
    }

    private static boolean isRar (byte[] content) {
        return content.length >= 7
                && content[0] == 'R' && content[1] == 'a' && content[2] == 'r' && content[3] == '!'
                && content[4] == 0x1A && content[5] == 0x07
                && (content[6] == 0x00
                || (content.length >= 8 && content[6] == 0x01 && content[7] == 0x00));
    }

    private static String simpleName (String entryName) {
        String name = entryName.replace ('\\', '/');
        int index = name.lastIndexOf ('/');
        name = index < 0 ? name : name.substring (index + 1);
        name = name.replaceAll ("[\\\\/:*?\"<>|]", "_").trim ();
        return name.equals (".") || name.equals ("..") ? "" : name;
    }

    private static String preferred (Set<String> names, int apiLanguage) {
        return names.stream ()
                .min (Comparator
                        .comparingInt (MovieScannerService::extensionRank)
                        .thenComparingInt ((String name) ->
                                apiLanguage != UNKNOWN_LANGUAGE && languageRank (name) == apiLanguage ? 0 : 1)
                        .thenComparingInt (MovieScannerService::languageRank)
                        .thenComparing (Comparator.naturalOrder ()))
                .orElseThrow ();
    }

    private static int languageRank (Lang lang) {
        if (lang == null) {
            return UNKNOWN_LANGUAGE;
        }
        Set<String> keys = new HashSet<> ();
        lang.langlist ().forEach ((key, enabled) -> {
            if (Boolean.TRUE.equals (enabled) && key != null) {
                keys.add (key.toLowerCase (Locale.ROOT));
            }
        });
        String desc = lang.desc () == null ? "" : lang.desc ().toLowerCase (Locale.ROOT);

        boolean bilingual = containsAny (desc, "双语", "中英", "bilingual") || keys.contains ("langdou");
        boolean chs = containsAny (desc, "简体", "简中", "中文", "chs", "hans", "zh_cn")
                || containsAny (keys, "langchs", "langsc", "langcn", "langhans", "langsimple");
        boolean cht = containsAny (desc, "繁体", "繁中", "cht", "hant", "zh_tw")
                || containsAny (keys, "langcht", "langtc", "langtw", "langhant", "langtraditional");
        boolean eng = containsAny (desc, "英文", "eng", "english")
                || containsAny (keys, "langeng", "langen", "langenglish");

        if (bilingual) {
            chs = true;
            eng = true;
        }
        return languageRank (chs, cht, eng);
    }

    private static int languageRank (String name) {
        String normalized = name.toLowerCase (Locale.ROOT)
                .replace ('-', '_').replace (' ', '_').replace ('&', '_').replace ('+', '_').replace ('.', '_');
        Set<String> tokens = new HashSet<> (Arrays.asList (normalized.split ("[^a-z0-9\u4e00-\u9fff]+")));
        boolean chs = tokens.contains ("chs") || tokens.contains ("sc") || tokens.contains ("cn")
                || tokens.contains ("hans") || tokens.contains ("simplified")
                || normalized.contains ("简体") || normalized.contains ("简中")
                || normalized.contains ("简英") || normalized.contains ("中英") || normalized.contains ("简繁");
        boolean cht = tokens.contains ("cht") || tokens.contains ("tc") || tokens.contains ("tw")
                || tokens.contains ("hant") || tokens.contains ("traditional")
                || normalized.contains ("繁体") || normalized.contains ("繁中") || normalized.contains ("繁英");
        boolean eng = tokens.contains ("eng") || tokens.contains ("en") || tokens.contains ("english")
                || ((chs || cht) && normalized.contains ("英"));
        return languageRank (chs, cht, eng);
    }

    private static int languageRank (boolean chs, boolean cht, boolean eng) {
        if (chs && eng) {
            return 0;
        }
        if (chs) {
            return 1;
        }
        if (cht && eng) {
            return 2;
        }
        if (cht) {
            return 3;
        }
        return eng ? 4 : UNKNOWN_LANGUAGE;
    }

    private static boolean containsAny (String text, String... values) {
        for (String value : values) {
            if (text.contains (value)) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsAny (Set<String> values, String... candidates) {
        for (String candidate : candidates) {
            if (values.contains (candidate)) {
                return true;
            }
        }
        return false;
    }

    private static int extensionRank (String name) {
        return formatRank (name);
    }

    private static String extensionOf (String name) {
        String lower = name.toLowerCase (Locale.ROOT);
        for (String extension : SUBTITLE_EXTENSIONS) {
            if (lower.endsWith (extension)) {
                return extension;
            }
        }
        return ".srt";
    }

    private static String extensionFromUrl (String url) {
        String path = url;
        try {
            path = URI.create (url).getPath ();
        } catch (RuntimeException ignored) {
            int index = path.indexOf ('?');
            if (index >= 0) {
                path = path.substring (0, index);
            }
        }
        String lower = path.toLowerCase (Locale.ROOT);
        for (String extension : SUBTITLE_EXTENSIONS) {
            if (lower.endsWith (extension)) {
                return extension;
            }
        }
        return ".srt";
    }

    private SearchResponse searchWithFallback (Path video, String primaryQuery) {
        List<String> queries = buildSearchQueries (primaryQuery);
        if (queries.isEmpty ()) {
            queries = List.of (primaryQuery);
        }
        SearchResponse last = null;
        for (int i = 0; i < queries.size (); i++) {
            String query = queries.get (i);
            logger.debug ("searching subtitle for {} with query [{}] ({}/{})", video, query, i + 1, queries.size ());
            SearchResponse result = finder.search (query);
            if (result != null && !result.subs ().isEmpty ()) {
                if (i > 0) {
                    logger.info ("subtitle search for {} matched with fallback query [{}]", video, query);
                }
                return result;
            }
            if (result != null) {
                last = result;
            }
        }
        return last == null ? new SearchResponse (0, null) : last;
    }

    /**
     * 生成依次尝试的搜索词：完整清洗结果优先，未命中时回退到中文片名、
     * 去掉发布年份的标题、英文片名及其前几个单词。
     *
     * @param video 视频文件路径
     * @return 去重后的搜索词候选列表
     */
    static List<String> buildSearchQueries (Path video) {
        if (video == null || video.getFileName () == null) {
            return List.of ();
        }
        String primary = buildSearchName (video);
        if (primary.length () < 2) {
            primary = stripExtension (video.getFileName ().toString ());
        }
        return buildSearchQueries (primary);
    }

    private static List<String> buildSearchQueries (String primary) {
        LinkedHashSet<String> candidates = new LinkedHashSet<> ();
        if (!StringUtil.isEmpty (primary)) {
            candidates.add (primary.trim ());
        }
        String cjk = leadingCjkTitle (primary);
        addSearchCandidate (candidates, cjk);
        addSearchCandidate (candidates, stripTrailingYear (cjk));

        String english = extractEnglishTitle (primary);
        if (english != null) {
            addSearchCandidate (candidates, english);
            addSearchCandidate (candidates, stripTrailingYear (english));
            addSearchCandidate (candidates, shortenSearchTitle (stripTrailingYear (english)));
        } else {
            String normalized = normalizeSearchText (primary);
            addSearchCandidate (candidates, normalized);
            addSearchCandidate (candidates, stripTrailingYear (normalized));
            addSearchCandidate (candidates, shortenSearchTitle (stripTrailingYear (normalized)));
        }
        addSearchCandidate (candidates, stripTrailingYear (normalizeSearchText (primary)));
        return candidates.stream ().limit (5).toList ();
    }

    private static void addSearchCandidate (Set<String> candidates, String value) {
        if (StringUtil.isEmpty (value)) {
            return;
        }
        String candidate = value.trim ().replaceAll ("\\s+", " ");
        if (candidate.length () < 3) {
            return;
        }
        candidates.add (candidate);
    }

    private static String leadingCjkTitle (String text) {
        if (StringUtil.isEmpty (text)) {
            return null;
        }
        Matcher matcher = LEADING_CJK_TITLE.matcher (text);
        if (!matcher.find ()) {
            return null;
        }
        String prefix = matcher.group ();
        if (!containsHan (prefix)) {
            return null;
        }
        prefix = trimTitleEdges (prefix);
        return prefix.isEmpty () ? null : prefix.replaceAll ("\\s+", " ").trim ();
    }

    private static String extractEnglishTitle (String text) {
        if (StringUtil.isEmpty (text)) {
            return null;
        }
        String rest = text;
        Matcher matcher = LEADING_CJK_TITLE.matcher (rest);
        if (matcher.find ()) {
            String prefix = matcher.group ();
            if (containsHan (prefix)) {
                rest = rest.substring (prefix.length ());
            }
        }
        rest = trimTitleEdges (rest);
        if (rest.isEmpty ()) {
            return null;
        }
        String candidate = rest;
        boolean hasLatin = candidate.codePoints ().anyMatch (cp ->
                (cp >= 'A' && cp <= 'Z') || (cp >= 'a' && cp <= 'z'));
        return hasLatin ? normalizeSearchText (candidate) : null;
    }

    private static boolean containsHan (String text) {
        if (StringUtil.isEmpty (text)) {
            return false;
        }
        return text.codePoints ().anyMatch (cp ->
                Character.UnicodeScript.of (cp) == Character.UnicodeScript.HAN);
    }

    private static String normalizeSearchText (String text) {
        if (StringUtil.isEmpty (text)) {
            return null;
        }
        String normalized = SEARCH_TITLE_SEPARATORS.matcher (text).replaceAll (" ");
        normalized = trimTitleEdges (normalized);
        return normalized.replaceAll ("\\s+", " ").trim ();
    }

    private static String trimTitleEdges (String text) {
        if (text == null) {
            return null;
        }
        return TITLE_EDGE_TRIM.matcher (text).replaceAll ("");
    }

    private static String stripTrailingYear (String text) {
        if (StringUtil.isEmpty (text)) {
            return text;
        }
        String stripped = TRAILING_YEAR.matcher (text).replaceFirst ("");
        stripped = trimTitleEdges (stripped);
        return stripped.isEmpty () ? text : stripped;
    }

    private static String shortenSearchTitle (String title) {
        if (StringUtil.isEmpty (title)) {
            return null;
        }
        String[] words = title.trim ().split ("\\s+");
        if (words.length <= 4) {
            return null;
        }
        return String.join (" ", Arrays.copyOf (words, 4));
    }

    /**
     * 根据视频文件名生成 ASSRT 搜索词。只取文件名，不带目录；并剔除站点广告、
     * 画质/片源/编码/音轨/字幕语言等干扰信息。
     *
     * @param video 视频文件路径
     * @return 清洗后的搜索词；无法清洗时回退到去扩展名的原始文件名
     */
    static String buildSearchName (Path video) {
        if (video == null || video.getFileName () == null) {
            return "";
        }
        String rawName = stripExtension (video.getFileName ().toString ());
        try {
            String cleaned = removeBracketNoise (rawName);
            cleaned = URL_NOISE.matcher (cleaned).replaceAll (" ");
            cleaned = AD_WORD_NOISE.matcher (cleaned).replaceAll (" ").trim ();

            int cut = cleaned.length ();
            Matcher english = ENGLISH_NOISE.matcher (cleaned);
            if (english.find ()) {
                cut = Math.min (cut, english.start ());
            }
            Matcher chinese = CHINESE_NOISE.matcher (cleaned);
            if (chinese.find ()) {
                cut = Math.min (cut, chinese.start ());
            }
            if (cut < cleaned.length ()) {
                cleaned = cleaned.substring (0, cut);
            }
            cleaned = EDGE_SEPARATORS.matcher (cleaned).replaceAll ("");
            cleaned = cleaned.replaceAll ("\\s+", " ").trim ();

            // 片名本身已包含年份时，去掉重复的发布年份，如 神奇女侠1984-2020
            Matcher duplicateYear = DUPLICATE_YEAR.matcher (cleaned);
            if (duplicateYear.matches ()) {
                cleaned = duplicateYear.group (1);
            }
            // 去掉年份后直接拼接的发布组，如 Movie.2020-FGT
            Matcher releaseGroup = TRAILING_RELEASE_GROUP.matcher (cleaned);
            if (releaseGroup.matches ()) {
                cleaned = releaseGroup.group (1);
            }
            cleaned = EDGE_SEPARATORS.matcher (cleaned).replaceAll ("");
            cleaned = cleaned.replaceAll ("\\s+", " ").trim ();
            return cleaned.isEmpty () ? rawName : cleaned;
        } catch (RuntimeException ex) {
            return rawName;
        }
    }

    private static String removeBracketNoise (String name) {
        Matcher matcher = BRACKET_GROUP.matcher (name);
        StringBuffer buffer = new StringBuffer ();
        while (matcher.find ()) {
            String whole = matcher.group ();
            String inner = whole.substring (1, whole.length () - 1);
            if (SITE_OR_AD.matcher (inner).find ()
                    || CHINESE_NOISE.matcher (inner).find ()
                    || ENGLISH_NOISE.matcher (inner).find ()) {
                matcher.appendReplacement (buffer, " ");
            } else {
                matcher.appendReplacement (buffer, Matcher.quoteReplacement (whole));
            }
        }
        matcher.appendTail (buffer);
        return buffer.toString ();
    }

    private static String stripExtension (String fileName) {
        int index = fileName.lastIndexOf ('.');
        return index > 0 ? fileName.substring (0, index) : fileName;
    }
}
