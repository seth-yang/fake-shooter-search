package org.dreamwork.tools.subtitles.finder.assrt;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;

import java.util.List;

/**
 * 字幕接口返回的 {@code sub} 对象。
 *
 * @param result  接口执行结果，如 "succeed"
 * @param action  接口动作，如 "search"
 * @param keyword 搜索关键词，仅 search 接口返回
 * @param subs    字幕列表
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record SubResult(
        @JsonProperty("result") String result,
        @JsonProperty("action") String action,
        @JsonProperty("keyword") String keyword,
        @JsonProperty("subs")
        @JsonDeserialize(using = SubListDeserializer.class)
        List<Sub> subs
) {

    public SubResult {
        subs = subs == null ? List.of() : List.copyOf(subs);
    }
}
