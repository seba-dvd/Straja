package com.straja.monitor.config;

import com.straja.monitor.service.CheckRunService;
import com.straja.monitor.service.CheckScheduler;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.SchedulingConfigurer;
import org.springframework.scheduling.config.ScheduledTaskRegistrar;
import org.springframework.scheduling.support.CronTrigger;

/** Wires the scheduler tick and the nightly purge. Disabled in tests, which trigger runs by hand. */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(prefix = "straja.monitor.scheduler", name = "enabled", havingValue = "true", matchIfMissing = true)
public class SchedulingConfig implements SchedulingConfigurer {

    private final CheckScheduler scheduler;
    private final CheckRunService runService;
    private final MonitorProperties properties;

    public SchedulingConfig(CheckScheduler scheduler, CheckRunService runService, MonitorProperties properties) {
        this.scheduler = scheduler;
        this.runService = runService;
        this.properties = properties;
    }

    @Override
    public void configureTasks(ScheduledTaskRegistrar registrar) {
        registrar.addFixedDelayTask(scheduler::runDueChecks, properties.scheduler().tick());
        registrar.addTriggerTask(runService::purgeOldResults, new CronTrigger(properties.scheduler().purgeCron()));
    }
}
