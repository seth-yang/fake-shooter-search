package org.dreamwork.tools.subtitles.finder.assrt;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 字幕压缩包内的文件条目，对应 {@code filelist} 中的元素。
 *
 * @param f   文件名
 * @param s   文件大小
 * @param url 文件下载地址
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record FileEntry(
        @JsonProperty("f") String f,
        @JsonProperty("s") String s,
        @JsonProperty("url") String url
) {
}
