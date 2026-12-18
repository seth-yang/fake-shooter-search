package org.dreamwork.tools.subtitles.finder.assrt;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.Map;

/**
 * 字幕语言信息，对应响应中的 {@code lang} 字段。
 *
 * @param desc     语言描述，例如 "双语"
 * @param langlist 语言列表，键为语言标识（如 langdou、langkor），值为是否包含该语言
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record Lang(
        @JsonProperty("desc") String desc,
        @JsonProperty("langlist") Map<String, Boolean> langlist
) {

    public Lang {
        langlist = langlist == null ? Map.of() : Map.copyOf(langlist);
    }

    @JsonIgnore
    public boolean langdou() {
        return Boolean.TRUE.equals(langlist.get("langdou"));
    }

    @JsonIgnore
    public boolean langkor() {
        return Boolean.TRUE.equals(langlist.get("langkor"));
    }
}
