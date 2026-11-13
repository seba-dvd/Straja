package com.straja.incident.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

/** Alerts are sent off the request thread (virtual threads, see spring.threads.virtual.enabled). */
@Configuration(proxyBeanMethods = false)
@EnableAsync
public class AsyncConfig {
}
