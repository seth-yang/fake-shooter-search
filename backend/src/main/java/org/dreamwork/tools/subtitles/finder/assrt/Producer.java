package org.dreamwork.tools.subtitles.finder.assrt;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 字幕发布人信息，对应响应中的 {@code producer} 字段。
 *
 * @param uploader 上传者
 * @param verifier 校订者
 * @param producer 制作者
 * @param source   字幕来源
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record Producer(
        @JsonProperty("uploader") String uploader,
        @JsonProperty("verifier") String verifier,
        @JsonProperty("producer") String producer,
        @JsonProperty("source") String source
) {
}
