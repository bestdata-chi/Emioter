package com.scaffold.business.scene.engine;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/** 每秒驱动一次场景定时条件与延时动作队列。 */
@Component
public class SceneScheduler {
    private static final Logger log = LoggerFactory.getLogger(SceneScheduler.class);
    private final SceneDelayQueue delays;
    private final SceneRuleEngine engine;
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
        Thread thread = new Thread(runnable, "scene-scheduler");
        thread.setDaemon(true);
        return thread;
    });

    public SceneScheduler(SceneDelayQueue delays, SceneRuleEngine engine) {
        this.delays = delays;
        this.engine = engine;
        scheduler.scheduleWithFixedDelay(this::tick, 1, 1, TimeUnit.SECONDS);
    }

    private void tick() {
        try {
            delays.drain();
        } catch (RuntimeException ex) {
            log.error("Scene delay queue tick failed", ex);
        }
        try {
            engine.tickTimers();
        } catch (RuntimeException ex) {
            log.error("Scene timer tick failed", ex);
        }
    }

    @PreDestroy
    public void shutdown() {
        scheduler.shutdownNow();
    }
}
