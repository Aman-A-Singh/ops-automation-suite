package com.ops.generator;

import com.ops.generator.config.GeneratorProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Entry point for the synthetic-ops-data-generator CLI and REST microservice.
 */
@SpringBootApplication
@EnableScheduling
@EnableConfigurationProperties(GeneratorProperties.class)
public class SyntheticOpsDataGeneratorApplication {

    public static void main(String[] args) {
        SpringApplication.run(SyntheticOpsDataGeneratorApplication.class, args);
    }
}
