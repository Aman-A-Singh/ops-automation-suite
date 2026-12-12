package com.ops.generator.config;

import com.ops.generator.service.DataGeneratorService;
import com.ops.generator.service.StorageGeneratorService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

/**
 * Automatically populates database tables and storage directories on startup
 * when {@code generator.auto-run-on-startup=true}.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class StartupRunner implements CommandLineRunner {

    private final GeneratorProperties properties;
    private final DataGeneratorService dataGeneratorService;
    private final StorageGeneratorService storageGeneratorService;

    @Override
    public void run(String... args) {
        storageGeneratorService.ensureDirectories();
        if (!properties.isAutoRunOnStartup()) {
            log.info("Auto-run on startup is disabled (generator.auto-run-on-startup=false). Ready for REST/drip triggers.");
            return;
        }
        dataGeneratorService.run(null, "STARTUP");
    }
}
