package org.dreamwork.tools.subtitles.finder.assrt;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * 字幕信息，对应 API 文档 "数据类型 / subs" 中描述的结构。
 * 详细字段（filename、url、filelist 等）仅在 detail 等接口中出现，搜索结果中为 null。
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record Sub(
        @JsonProperty("id") long id,
        @JsonProperty("native_name") String nativeName,
        @JsonProperty("revision") int revision,
        @JsonProperty("upload_time") String uploadTime,
        @JsonProperty("subtype") String subtype,
        @JsonProperty("vote_score") int voteScore,
        @JsonProperty("release_site") String releaseSite,
        @JsonProperty("videoname") String videoname,
        @JsonProperty("vote_machine_translate") Boolean voteMachineTranslate,
        @JsonProperty("lang") Lang lang,
        @JsonProperty("filename") String filename,
        @JsonProperty("size") Long size,
        @JsonProperty("url") String url,
        @JsonProperty("view_count") Integer viewCount,
        @JsonProperty("down_count") Integer downCount,
        @JsonProperty("title") String title,
        @JsonProperty("filelist") List<FileEntry> filelist,
        @JsonProperty("producer") Producer producer
) {

    public Sub {
        filelist = filelist == null ? List.of() : List.copyOf(filelist);
    }
}
