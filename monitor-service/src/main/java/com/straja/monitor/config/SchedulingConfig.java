package com.straja.monitor.config;

import com.straja.monitor.service.CheckRunService;
import com.straja.monitor.service.CheckScheduler;
import com.straja.monitor.signal.SignalProperties;
import com.straja.monitor.signal.SignalReconciler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.SchedulingConfigurer;
import org.springframework.scheduling.config.ScheduledTaskRegistrar;
import org.springframework.scheduling.support.CronTrigger;

/** Wires the scheduler tick, signal reconciliation and the nightly purge. Disabled in tests, which trigger runs by hand. */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(prefix = "straja.monitor.scheduler", name = "enabled", havingValue = "true", matchIfMissing = true)
public class SchedulingConfig implements SchedulingConfigurer {

    private static final Logger log = LoggerFactory.getLogger(SchedulingConfig.class);

    private final CheckScheduler scheduler;
    private final CheckRunService runService;
    private final SignalReconciler reconciler;
    private final SignalProperties signalProperties;
    private final MonitorProperties properties;

    public SchedulingConfig(CheckScheduler scheduler, CheckRunService runService, SignalReconciler reconciler,
                            SignalProperties signalProperties, MonitorProperties properties) {
        this.scheduler = scheduler;
        this.runService = runService;
        this.reconciler = reconciler;
        this.signalProperties = signalProperties;
        this.properties = properties;
    }

    @Override
    public void configureTasks(ScheduledTaskRegistrar registrar) {
        registrar.addFixedDelayTask(scheduler::runDueChecks, properties.scheduler().tick());
        if (signalProperties.enabled()) {
            registrar.addFixedDelayTask(this::reconcileSignals, properties.scheduler().tick());
        }
        registrar.addTriggerTask(runService::purgeOldResults, new CronTrigger(properties.scheduler().purgeCron()));
    }

    private void reconcileSignals() {
        try {
            reconciler.reconcile();
        } catch (RuntimeException e) {
            log.error("Signal reconciliation failed", e);
        }
    }
}
