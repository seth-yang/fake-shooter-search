package org.dreamwork.tools.subtitles.finder.model;

/**
 * 仓库目录扫描出的媒体文件信息。
 */
public class MovieFileInfo {
    /** 相对于仓库根目录的路径，使用 / 分隔 */
    public final String path;
    /** 文件名 */
    public final String name;
    /** 文件大小（字节） */
    public final long size;
    /** 同目录下是否已存在对应字幕文件 */
    public final boolean hasSubtitle;

    public MovieFileInfo (String path, String name, long size, boolean hasSubtitle) {
        this.path = path;
        this.name = name;
        this.size = size;
        this.hasSubtitle = hasSubtitle;
    }
}
