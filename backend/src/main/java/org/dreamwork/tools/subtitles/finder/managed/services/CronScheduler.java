package org.dreamwork.tools.subtitles.finder.managed.services;

import com.cronutils.model.Cron;
import com.cronutils.model.definition.CronDefinition;
import com.cronutils.model.definition.CronDefinitionBuilder;
import com.cronutils.model.time.ExecutionTime;
import com.cronutils.parser.CronParser;
import jakarta.annotation.PreDestroy;
import jakarta.annotation.Resource;
import org.dreamwork.util.StringUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Map;
import java.util.concurrent.*;

/**
 * 基于 cron-utils + 虚拟线程的轻量 cron 调度器。
 * 支持任意 Quartz 6 位 cron 表达式，如：
 * "0 0 7 * * ?"    每天 07:00
 * "0 0/5 * * * ?"  每 5 分钟
 * "0 0 7,19 * * ?" 每天 07:00 和 19:00
 * <p>
 * 时区默认 Asia/Shanghai，可通过构造传入。
 * <p>
 * 内部由一个单线程 {@code scheduler} 负责到点唤醒，到点后将真正任务 {@code submit} 到虚拟线程池执行，
 * 避免长任务阻塞后续的定时调度。
 */
@Resource
public class CronScheduler {
    private static final Logger logger = LoggerFactory.getLogger (CronScheduler.class);

    /** 调度时区 */
    private final ZoneId zone;
    /** 负责到点唤醒的单线程调度器 */
    private final ScheduledExecutorService scheduler;
    /** 真正执行任务的虚拟线程池 */
    private final ExecutorService virtualExecutor;

    /**
     * taskId → 当前排期的 ScheduledFuture（用于 cancel）
     */
    private final Map<String, ScheduledFuture<?>> futures = new ConcurrentHashMap<> ();

    /**
     * 使用默认时区（Asia/Shanghai）构造调度器。
     */
    public CronScheduler () {
        this (ZoneId.of ("Asia/Shanghai"));
    }

    /**
     * 使用指定时区构造调度器。
     *
     * @param zone 调度时区
     */
    public CronScheduler (ZoneId zone) {
        this.zone = zone;
        this.scheduler = Executors.newSingleThreadScheduledExecutor (r -> {
            Thread t = new Thread (r, "cron-scheduler");
            t.setDaemon (true);
            return t;
        });
        this.virtualExecutor = Executors.newVirtualThreadPerTaskExecutor ();
    }

    /**
     * 销毁时停止调度与执行线程池。
     */
    @PreDestroy
    public void destroy () {
        logger.info ("CronScheduler shutting down...");
        futures.clear ();
        scheduler.shutdownNow ();
        virtualExecutor.close (); // 等虚拟线程跑完
        logger.info ("CronScheduler stopped");
    }

    // ==================== 公开 API ====================

    /**
     * 校验 Quartz cron 表达式是否合法。
     *
     * @param cronExpression Quartz cron 表达式
     * @throws IllegalArgumentException 表达式为空或非法时
     */
    public static void validateCron (String cronExpression) {
        parseCron (cronExpression);
    }

    private static Cron parseCron (String cronExpression) {
        if (cronExpression == null || cronExpression.isBlank ()) {
            throw new IllegalArgumentException ("cronExpression must not be empty");
        }
        CronDefinition def = CronDefinitionBuilder.instanceDefinitionFor (com.cronutils.model.CronType.QUARTZ);
        CronParser parser = new CronParser (def);
        try {
            return parser.parse (cronExpression.trim ());
        } catch (Exception e) {
            throw new IllegalArgumentException ("invalid cron expression: " + cronExpression, e);
        }
    }

    /**
     * 注册一个 cron 任务，返回 taskId 用于 cancel。使用调度器默认时区。
     *
     * @param cronExpression Quartz 6 位 cron 表达式
     * @param task           到点执行的任务
     * @return 任务 id
     */
    public String schedule (String cronExpression, TaskJob task) {
        return schedule (cronExpression, task, zone);
    }

    /**
     * 注册一个 cron 任务，返回 taskId 用于 cancel。
     *
     * @param cronExpression Quartz 6 位 cron 表达式
     * @param task           到点执行的任务
     * @param timeZone       本次调度使用的时区
     * @return 任务 id
     * @throws IllegalArgumentException 表达式为 null 或非法时
     */
    public String schedule (String cronExpression, TaskJob task, ZoneId timeZone) {
        if (cronExpression == null || task == null) {
            throw new IllegalArgumentException ("cronExpression and task must not be null");
        }

        String taskId = StringUtil.uuid ();
        Cron cron = parseCron (cronExpression);

        ExecutionTime executionTime = ExecutionTime.forCron (cron);

        if (logger.isDebugEnabled ()) {
            logger.debug ("registered cron task id={} expr='{}' zone={}", taskId, cronExpression, timeZone);
        }

        // 首次排期
        ScheduledFuture<?> future = scheduler.schedule (
                () -> runTask (taskId, task, executionTime, timeZone),
                computeDelay (executionTime, timeZone),
                TimeUnit.MILLISECONDS
        );
        futures.put (taskId, future);

        return taskId;
    }

    /**
     * 取消一个已注册的任务。
     *
     * @param taskId 由 {@link #schedule(String, TaskJob)} 返回的任务 id
     */
    public void cancel (String taskId) {
        if (taskId == null) return;
        var f = futures.remove (taskId);
        if (f != null) {
            f.cancel (false);  // 不中断正在跑的，等它自然结束
            if (logger.isDebugEnabled ()) {
                logger.debug ("cancelled cron task id={}", taskId);
            }
        }
    }

    // ==================== 内部 ====================

    /**
     * 到点执行任务并递归排期下一轮。
     *
     * @param taskId        任务 id
     * @param job           任务
     * @param executionTime 已解析的 cron 执行时间信息
     * @param timeZone      时区
     */
    private void runTask (String taskId, TaskJob job, ExecutionTime executionTime, ZoneId timeZone) {
        // 排下一次（递归）
        try {
            long delay = computeDelay (executionTime, timeZone);
            ScheduledFuture<?> next = scheduler.schedule (
                    () -> runTask (taskId, job, executionTime, timeZone),
                    delay, TimeUnit.MILLISECONDS
            );
            // 如果旧 future 还在（任务还没跑完），替换它，方便 cancel
            futures.put (taskId, next);

            // 实际执行：丢虚拟线程
            virtualExecutor.submit (() -> {
                try {
                    var at = resolveTrigAt (executionTime, timeZone);
                    job.execute (at);
                } catch (Throwable ex) {
                    logger.error ("cron task id={} failed.", taskId);
                    logger.error (ex.getMessage (), ex);
                }
            });
        } catch (Exception e) {
            logger.error ("failed to reschedule cron task id={}", taskId);
            logger.error (e.getMessage (), e);
        }
    }

    /**
     * 解析本次触发对应的时间点（取离当前最近的上一次或下一次触发时刻）。
     *
     * @param exec  已解析的 cron 执行时间信息
     * @param zone  时区
     * @return 触发时刻的 LocalTime
     */
    private LocalTime resolveTrigAt (ExecutionTime exec, ZoneId zone) {
        ZonedDateTime nowZdt = ZonedDateTime.now (zone);
        long nowMs = nowZdt.toInstant ().toEpochMilli ();

        ZonedDateTime last = exec.lastExecution (nowZdt).orElse (null);
        ZonedDateTime next = exec.nextExecution (nowZdt).orElseThrow ();

        if (last == null) {
            // 还没执行过任何一轮 → 用 next（首次触发就是 next 本身）
            return next.toLocalTime ().withNano (0);
        }

        return (Math.abs (nowMs - last.toInstant ().toEpochMilli ())
                < Math.abs (nowMs - next.toInstant ().toEpochMilli ()))
                ? last.toLocalTime ().withNano (0)
                : next.toLocalTime ().withNano (0);
    }

    /**
     * 计算到下一次触发时刻的延迟（毫秒）。
     *
     * @param executionTime 已解析的 cron 执行时间信息
     * @param timeZone      时区
     * @return 延迟毫秒数（下一次触发在当前时刻之后）
     */
    private long computeDelay (ExecutionTime executionTime, ZoneId timeZone) {
        ZonedDateTime now = ZonedDateTime.now (timeZone);
        ZonedDateTime next = executionTime.nextExecution (now).orElseThrow (
                () -> new IllegalStateException ("cron expression produced no next execution: " + executionTime)
        );
        if (next.isBefore (now) || next.equals (now)) {
            // 理论上不会到这里，兜底防死循环
            return Duration.ofSeconds (1).toMillis ();
        }
        return Duration.between (now, next).toMillis ();
    }

    /**
     * 可被调度的定时任务定义。
     */
    public interface TaskJob {
        /**
         * 到点执行。
         *
         * @param at 本次触发对应的时间点
         */
        void execute (LocalTime at);
    }
}
