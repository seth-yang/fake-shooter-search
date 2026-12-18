package org.dreamwork.tools.subtitles.finder.managed.services;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.Resource;
import org.dreamwork.tools.subtitles.finder.assrt.AssrtException;
import org.dreamwork.tools.subtitles.finder.assrt.SearchResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.Objects;

/**
 * ASSRT 字幕搜索工具类。
 *
 * <p>Token 优先读取系统设置 {@code assrt.token}，未配置时回退到系统属性
 * {@code -Dassrt.token=TOKEN} 或环境变量 {@code ASSRT_TOKEN}；
 * 也可以直接调用 {@link #search(String, String)} 显式传入。</p>
 *
 * <p>服务由 assrt.net 提供：<a href="https://assrt.net/api/doc">...</a></p>
 */
@Resource
public class AssrtFinder {
    private final Logger logger = LoggerFactory.getLogger (AssrtFinder.class);

    @Resource
    private DatabaseService databaseService;
    /**
     * 搜索接口地址。
     */
    public static final String SEARCH_URL = "https://api.assrt.net/v1/sub/search";

    /** 字幕详情接口地址，下载地址只在该接口返回。 */
    public static final String DETAIL_URL = "https://api.assrt.net/v1/sub/detail";

    private static final String TOKEN_PROPERTY = "assrt.token";
    private static final String TOKEN_ENV = "ASSRT_TOKEN";

    private static final Map<Integer, String> ERROR_MESSAGES = Map.ofEntries (
            Map.entry (1, "no such user / 用户不存在"),
            Map.entry (101, "length of keyword must be longer than 3 / 搜索关键词长度必须大于3"),
            Map.entry (20000, "your request is missing essential arguments / 请求缺少参数"),
            Map.entry (20001, "invalid token / Token不存在"),
            Map.entry (20400, "API endpoint not found / API终结点不存在"),
            Map.entry (20900, "subtitle not found / 字幕不存在"),
            Map.entry (30000, "server is encounting errors / 服务器错误"),
            Map.entry (30001, "database is unavailable / 数据库不可用"),
            Map.entry (30002, "search engine is unavailable / 搜索引擎不可用"),
            Map.entry (30300, "API is temporarily unavailable / API暂时不可用"),
            Map.entry (30900, "you are exceeding request limits / 配额超限")
    );

    private static final ObjectMapper MAPPER = new ObjectMapper ()
            .configure (DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    private static final HttpClient HTTP_CLIENT = HttpClient.newBuilder ()
            .connectTimeout (Duration.ofSeconds (10))
            .followRedirects (HttpClient.Redirect.NORMAL)
            .build ();

    /**
     * 按名称搜索字幕。Token 从系统属性或环境变量读取。
     *
     * @param name 搜索关键词，长度至少为 3
     * @return 与 API 文档结构一致的响应对象，包含 status 与 sub 结果
     * @throws IllegalArgumentException 关键词或 Token 无效
     * @throws IllegalStateException    未提供 Token
     * @throws AssrtException           API 返回错误、网络错误或响应无法解析
     */
    public SearchResponse search (String name) {
        return search (name, resolveToken ());
    }

    /**
     * 按名称搜索字幕，并显式指定 Token。
     *
     * @param name  搜索关键词，长度至少为 3
     * @param token API Token
     * @return 与 API 文档结构一致的响应对象
     */
    public SearchResponse search (String name, String token) {
        Objects.requireNonNull (name, "name must not be null");
        String keyword = name.trim ();
        if (keyword.length () < 3) {
            throw new IllegalArgumentException ("搜索关键词长度至少为 3");
        }
        if (token == null || token.isBlank ()) {
            throw new IllegalArgumentException ("token must not be blank");
        }

        if (logger.isDebugEnabled ()) {
            logger.debug ("search subtitle using keyword: {}", keyword);
        }
        return get (SEARCH_URL + "?q=" + encode (keyword), token);
    }

    /**
     * 按字幕 ID 获取详情，下载地址只在详情中返回。
     *
     * @param id 字幕 ID
     * @return 详情响应
     */
    public SearchResponse detail (long id) {
        return detail (id, resolveToken ());
    }

    /**
     * 按字幕 ID 获取详情，并显式指定 Token。
     *
     * @param id    字幕 ID
     * @param token API Token
     * @return 详情响应
     */
    public SearchResponse detail (long id, String token) {
        if (id <= 0) {
            throw new IllegalArgumentException ("id must be positive");
        }
        if (token == null || token.isBlank ()) {
            throw new IllegalArgumentException ("token must not be blank");
        }
        return get (DETAIL_URL + "?id=" + id, token);
    }

    private SearchResponse get (String url, String token) {
        HttpRequest request = HttpRequest.newBuilder (URI.create (url))
                .timeout (Duration.ofSeconds (20))
                .header ("Accept", "application/json")
                .header ("User-Agent", "AssrtFinder/1.0")
                .header ("Authorization", "Bearer " + token.trim ())
                .GET ()
                .build ();

        try {
            HttpResponse<String> response = HTTP_CLIENT.send (
                    request, HttpResponse.BodyHandlers.ofString (StandardCharsets.UTF_8));
            return decode (response);
        } catch (IOException e) {
            throw new AssrtException (-1, 0, "请求 ASSRT API 失败: " + e.getMessage ());
        } catch (InterruptedException e) {
            Thread.currentThread ().interrupt ();
            throw new AssrtException (-1, 0, "请求 ASSRT API 被中断");
        }
    }

    private SearchResponse decode (HttpResponse<String> response) {
        JsonNode root;
        try {
            root = MAPPER.readTree (response.body ());
        } catch (JsonProcessingException e) {
            throw new AssrtException (-1, response.statusCode (), "解析 ASSRT API 响应失败: " + e.getMessage ());
        }

        int status = root.path ("status").asInt (-1);
        if (status != 0 || response.statusCode () >= 400) {
            throw new AssrtException (status, response.statusCode (), errorMessage (root, status));
        }

        try {
            return MAPPER.treeToValue (root, SearchResponse.class);
        } catch (JsonProcessingException e) {
            throw new AssrtException (status, response.statusCode (), "解析 ASSRT API 响应失败: " + e.getMessage ());
        }
    }

    private String errorMessage (JsonNode root, int status) {
        for (String key : new String[]{"message", "msg", "error", "errmsg"}) {
            JsonNode node = root.get (key);
            if (node != null && !node.isNull ()) {
                String text = node.asText ();
                if (!text.isBlank ()) {
                    return text;
                }
            }
        }
        String known = ERROR_MESSAGES.get (status);
        return known != null ? known : "ASSRT API 返回错误状态 " + status;
    }

    private String resolveToken () {
        String token = null;
        if (databaseService != null) {
            try {
                token = databaseService.getSystemConfigValue (TOKEN_PROPERTY);
            } catch (Exception ex) {
                logger.warn ("cannot read system config [{}]: {}", TOKEN_PROPERTY, ex.getMessage ());
            }
        }
        if (token == null || token.isBlank ()) {
            token = System.getProperty (TOKEN_PROPERTY);
        }
        if (token == null || token.isBlank ()) {
            token = System.getenv (TOKEN_ENV);
        }
        if (token == null || token.isBlank ()) {
            throw new IllegalStateException (
                    "未提供 ASSRT Token，请在系统设置中配置 assrt.token，或设置系统属性 -Dassrt.token=TOKEN 或环境变量 ASSRT_TOKEN");
        }
        return token.trim ();
    }

    private String encode (String value) {
        return URLEncoder.encode (value, StandardCharsets.UTF_8);
    }
}
