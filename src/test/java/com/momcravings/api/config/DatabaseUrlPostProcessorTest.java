package com.momcravings.api.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.logging.DeferredLogs;
import org.springframework.mock.env.MockEnvironment;

class DatabaseUrlPostProcessorTest {

    private final DatabaseUrlPostProcessor processor = new DatabaseUrlPostProcessor(new DeferredLogs());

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
    void acceptsQuotedValueAndPsqlCommand() {
        String expected = "jdbc:postgresql://ep-x.neon.tech/neondb?sslmode=require";
        assertThat(DatabaseUrlPostProcessor.convert("\"postgresql://u:p@ep-x.neon.tech/neondb?sslmode=require\""))
                .containsEntry("spring.datasource.url", expected);
        assertThat(DatabaseUrlPostProcessor.convert("psql 'postgresql://u:p@ep-x.neon.tech/neondb?sslmode=require&channel_binding=require'"))
                .containsEntry("spring.datasource.url", expected)
                .containsEntry("spring.datasource.password", "p");
    }

    @Test
    void readsDbUrlThenDatabaseUrl() {
        MockEnvironment env = new MockEnvironment().withProperty("DATABASE_URL", "postgresql://u:p@db-host/app");
        processor.postProcessEnvironment(env, new SpringApplication());
        assertThat(env.getProperty("spring.datasource.url")).isEqualTo("jdbc:postgresql://db-host/app?sslmode=require");
        assertThat(env.getProperty("spring.datasource.username")).isEqualTo("u");

        MockEnvironment both = new MockEnvironment()
                .withProperty("DB_URL", "jdbc:postgresql://primary/app?sslmode=require")
                .withProperty("DATABASE_URL", "postgresql://u:p@other/app");
        processor.postProcessEnvironment(both, new SpringApplication());
        assertThat(both.getProperty("spring.datasource.url")).isEqualTo("jdbc:postgresql://primary/app?sslmode=require");
    }

    @Test
    void fallsBackToSpringDatasourceUrl() {
        MockEnvironment env = new MockEnvironment().withProperty("spring.datasource.url", "postgresql://u:p@local/app");
        processor.postProcessEnvironment(env, new SpringApplication());
        assertThat(env.getProperty("spring.datasource.url")).isEqualTo("jdbc:postgresql://local/app?sslmode=require");
    }

    @Test
    void leavesEnvironmentAloneWhenNothingIsSet() {
        MockEnvironment env = new MockEnvironment();
        processor.postProcessEnvironment(env, new SpringApplication());
        assertThat(env.getPropertySources().contains(DatabaseUrlPostProcessor.SOURCE_NAME)).isFalse();
        assertThat(DatabaseUrlPostProcessor.convert(null)).isEmpty();
        assertThat(DatabaseUrlPostProcessor.convert("jdbc:postgresql://host/db?sslmode=require")).isEmpty();
    }
}
