package org.dreamwork.tools.subtitles.finder.model;

import java.util.List;

/**
 * 目录浏览结果，用于 Web UI 选择媒体仓库目录。
 */
public class DirectoryListing {
    /** 当前目录路径 */
    public final String path;
    /** 上一级目录；已经在允许浏览的根目录时为 null */
    public final String parent;
    /** 当前进程是否可写 */
    public final boolean writable;
    /** 子目录列表，只包含目录不包含文件 */
    public final List<Item> directories;

    public DirectoryListing (String path, String parent, boolean writable, List<Item> directories) {
        this.path = path;
        this.parent = parent;
        this.writable = writable;
        this.directories = directories;
    }

    public static class Item {
        public final String name;
        public final String path;

        public Item (String name, String path) {
            this.name = name;
            this.path = path;
        }
    }
}
