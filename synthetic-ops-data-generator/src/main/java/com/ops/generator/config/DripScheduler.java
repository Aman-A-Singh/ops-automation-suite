package com.ops.generator.config;

import com.ops.generator.service.DataGeneratorService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Optional scheduled drip generator that trickle-feeds new expired and active
 * database records and files to simulate continuous production traffic.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "generator.drip-mode", name = "enabled", havingValue = "true")
public class DripScheduler {

    private final DataGeneratorService dataGeneratorService;

    @Scheduled(cron = "${generator.drip-mode.cron:0 */2 * * * *}")
    public void dripTick() {
        log.info("Drip mode tick triggered");
        dataGeneratorService.runDrip();
    }
}
