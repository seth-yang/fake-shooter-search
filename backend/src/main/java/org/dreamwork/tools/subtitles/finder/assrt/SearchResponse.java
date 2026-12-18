package org.dreamwork.tools.subtitles.finder.assrt;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * ASSRT 搜索接口返回值，对应文档中的响应结构：
 * <pre>{@code
 * {
 *   "status": 0,
 *   "sub": { "subs": [...], "action": "search", "keyword": "...", "result": "succeed" }
 * }
 * }</pre>
 *
 * @param status 状态码，0 表示成功，非 0 表示错误
 * @param sub    字幕结果对象，出错时可能为 null
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record SearchResponse(
        @JsonProperty("status") int status,
        @JsonProperty("sub") SubResult sub
) {

    /**
     * 便捷方法：直接返回搜索到的字幕列表。
     */
    @JsonIgnore
    public List<Sub> subs() {
        return sub == null ? List.of() : sub.subs();
    }
}
