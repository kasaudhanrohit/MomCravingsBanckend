package com.momcravings.api.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.Test;

class DatabaseUrlPostProcessorTest {

    @Test
    void convertsNeonConnectionString() {
        Map<String, Object> props = DatabaseUrlPostProcessor.convert(
                "postgresql://neondb_owner:p%40ss@ep-x-pooler.c-5.ap-southeast-1.aws.neon.tech/neondb?sslmode=require&channel_binding=require");
        assertThat(props).containsEntry("spring.datasource.url",
                        "jdbc:postgresql://ep-x-pooler.c-5.ap-southeast-1.aws.neon.tech/neondb?sslmode=require")
                .containsEntry("spring.datasource.username", "neondb_owner")
                .containsEntry("spring.datasource.password", "p@ss");
    }

    @Test
    void addsSslAndKeepsPort() {
        assertThat(DatabaseUrlPostProcessor.convert("postgres://u:p@localhost:5433/app"))
                .containsEntry("spring.datasource.url", "jdbc:postgresql://localhost:5433/app?sslmode=require");
    }

    @Test
    void leavesJdbcUrlsAlone() {
        assertThat(DatabaseUrlPostProcessor.convert("jdbc:postgresql://host/db?sslmode=require")).isEmpty();
        assertThat(DatabaseUrlPostProcessor.convert(null)).isEmpty();
    }
}
