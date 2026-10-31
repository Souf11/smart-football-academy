package com.smartfootball.training;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.ContextConfiguration;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=validate")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers(disabledWithoutDocker = true)
@ContextConfiguration(classes = SchedulePersistenceTest.PersistenceConfiguration.class)
class SchedulePersistenceTest {
    @Configuration
    @EntityScan(basePackageClasses = ScheduledActivity.class)
    @EnableJpaRepositories(basePackageClasses = ScheduleRepository.class)
    static class PersistenceConfiguration { }
    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired ScheduleRepository repository;

    @Test
    void migrationAndRepositoryPreserveTeamAndEndpointIsolation() {
        UUID teamA = UUID.randomUUID();
        UUID teamB = UUID.randomUUID();
        var requestA = new ScheduleRequest(teamA, "Drills", Instant.parse("2026-11-03T12:00:00Z"), 90, "Pitch A", null);
        var training = repository.saveAndFlush(new ScheduledActivity(ActivityType.TRAINING, requestA));
        repository.saveAndFlush(new ScheduledActivity(ActivityType.TRAINING,
                new ScheduleRequest(teamB, "Drills", requestA.startsAt(), 60, "Pitch B", null)));
        repository.saveAndFlush(new ScheduledActivity(ActivityType.MATCH,
                new ScheduleRequest(teamA, "League match", requestA.startsAt(), 90, "Pitch A", "City Academy")));

        var page = repository.findAllByTypeAndTeamId(ActivityType.TRAINING, teamA, PageRequest.of(0, 20));
        assertThat(page.getContent()).extracting(ScheduledActivity::id).containsExactly(training.id());
        assertThat(repository.findByIdAndType(training.id(), ActivityType.MATCH)).isEmpty();
        assertThat(repository.findByIdAndType(training.id(), ActivityType.TRAINING)).isPresent();
    }
}
