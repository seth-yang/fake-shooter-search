package org.dreamwork.tools.subtitles.finder;

import org.dreamwork.injection.AInjectionContext;
import org.dreamwork.injection.ObjectContextFactory;
import org.dreamwork.injection.ShutdownHook;

@AInjectionContext (
    argumentDefinition = "subtitle-finder.json",
    config = "../conf/subtitle-finder.conf",
    scanPackages = "org.dreamwork.tools.subtitles.finder.managed", recursive = true,
    shutdownPort = 0    // 自动决定停止管理端口
)
public class SubtitleDownloader {
    public static void main (String[] args) throws Exception {
        if (ShutdownHook.isShutdownRequest (args)) {
            ShutdownHook.shutdown ();
        } else {
            ObjectContextFactory.start (SubtitleDownloader.class, args);
        }
    }
}