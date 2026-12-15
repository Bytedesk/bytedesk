package com.bytedesk.ticket.ticket;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.time.ZonedDateTime;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;

import com.bytedesk.ticket.ticket.enums.TicketStatusEnum;
import com.bytedesk.ticket.ticket_sla.TicketSlaStatusEnum;
import com.bytedesk.ticket.ticket_sla_record.TicketSlaRecordEntity;
import com.bytedesk.ticket.ticket_sla_record.TicketSlaRecordRepository;

@DataJpaTest
@AutoConfigureTestDatabase
@EntityScan(basePackages = { "com.bytedesk.ticket", "com.bytedesk.service.form",
        "com.bytedesk.core.upload", "com.bytedesk.core.base" })
@ContextConfiguration(classes = TicketVisibilitySettingsScopedJpaTest.TestConfig.class)
@TestPropertySource(properties = {
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.main.banner-mode=off"
})
class TicketSlaRecordRepositoryJpaTest {

    @Autowired
    private TestEntityManager entityManager;

    @Autowired
    private TicketSlaRecordRepository repository;

    @Test
    void terminalReconcileShouldAcceptNullInitialCursorAndAdvanceWithoutRepeatingRecords() {
        TicketEntity ticket = TicketEntity.builder()
                .uid("terminal-ticket")
                .status(TicketStatusEnum.VERIFIED_OK.name())
                .build();
        entityManager.persist(ticket);
        for (String uid : List.of("sla-001", "sla-002")) {
            entityManager.persist(TicketSlaRecordEntity.builder()
                    .uid(uid)
                    .ticketUid(ticket.getUid())
                    .status(TicketSlaStatusEnum.RUNNING.name())
                    .build());
        }
        entityManager.flush();
        entityManager.clear();

        List<String> statuses = List.of(TicketSlaStatusEnum.RUNNING.name());
        List<String> terminalStatuses = List.of(TicketStatusEnum.VERIFIED_OK.name());
        PageRequest page = PageRequest.of(0, 1);

        var first = repository.findTerminalReconcileCandidates(null, statuses, terminalStatuses, page);
        assertThat(first).extracting(record -> record.getUid()).containsExactly("sla-001");

        var second = repository.findTerminalReconcileCandidates(first.getFirst().getUid(),
                statuses, terminalStatuses, page);
        assertThat(second).extracting(record -> record.getUid()).containsExactly("sla-002");
        assertThat(repository.findTerminalReconcileCandidates(second.getFirst().getUid(),
                statuses, terminalStatuses, page)).isEmpty();
        assertThat(repository.findTerminalReconcileCandidates(null, statuses, terminalStatuses, page))
                .extracting(record -> record.getUid()).containsExactly("sla-001");
    }

    @Test
    void analyticsQueriesStayWithinCreatedTicketCohortAndReturnOnlySafeBreachFields() {
        ZonedDateTime createdAt = ZonedDateTime.parse("2026-12-10T12:00:00Z");
        TicketEntity inScope = TicketEntity.builder()
                .uid("analytics-ticket-a")
                .orgUid("org-a")
                .workgroupUid("group-a")
                .departmentUid("dept-a")
                .createdAt(createdAt)
                .ticketNumber("T-100")
                .priority("HIGH")
                .categoryUid("category-a")
                .status(TicketStatusEnum.PROCESSING.name())
                .build();
        TicketEntity outOfScope = TicketEntity.builder()
                .uid("analytics-ticket-b")
                .orgUid("org-b")
                .createdAt(createdAt)
                .ticketNumber("T-200")
                .status(TicketStatusEnum.PROCESSING.name())
                .build();
        entityManager.persist(inScope);
        entityManager.persist(outOfScope);
        entityManager.persist(TicketSlaRecordEntity.builder()
                .uid("sla-compliant")
                .ticketUid(inScope.getUid())
                .slaType("FIRST_RESPONSE")
                .status(TicketSlaStatusEnum.COMPLETED.name())
                .breached(false)
                .build());
        entityManager.persist(TicketSlaRecordEntity.builder()
                .uid("sla-breached")
                .ticketUid(inScope.getUid())
                .slaType("RESOLUTION")
                .status(TicketSlaStatusEnum.BREACHED.name())
                .breached(true)
                .dueAt(createdAt.plusHours(1))
                .breachedAt(createdAt.plusHours(2))
                .build());
        entityManager.persist(TicketSlaRecordEntity.builder()
                .uid("sla-open")
                .ticketUid(inScope.getUid())
                .slaType("CUSTOMER_VERIFY")
                .status(TicketSlaStatusEnum.RUNNING.name())
                .breached(false)
                .build());
        entityManager.persist(TicketSlaRecordEntity.builder()
                .uid("sla-canceled")
                .ticketUid(inScope.getUid())
                .slaType("CLAIM")
                .status(TicketSlaStatusEnum.CANCELED.name())
                .breached(false)
                .build());
        entityManager.persist(TicketSlaRecordEntity.builder()
                .uid("sla-other-org")
                .ticketUid(outOfScope.getUid())
                .slaType("RESOLUTION")
                .status(TicketSlaStatusEnum.BREACHED.name())
                .breached(true)
                .build());
        entityManager.flush();
        entityManager.clear();

        ZonedDateTime startAt = ZonedDateTime.parse("2026-12-10T00:00:00Z");
        ZonedDateTime endAt = ZonedDateTime.parse("2026-12-10T23:59:59Z");
        var counts = repository.countByTicketCohortAndStatus(
                "org-a", startAt, endAt, "group-a", null);

        assertThat(counts).hasSize(4);
        assertThat(counts.stream().collect(Collectors.toMap(
                row -> row.slaType() + ":" + row.normalizedStatus(), row -> row.count())))
                .containsEntry("FIRST_RESPONSE:COMPLIANT", 1L)
                .containsEntry("RESOLUTION:BREACHED", 1L)
                .containsEntry("CUSTOMER_VERIFY:OPEN", 1L)
                .containsEntry("CLAIM:CANCELED", 1L);

        var breaches = repository.findBreachesByTicketCohort(
                "org-a", startAt, endAt, "group-a", null, null, PageRequest.of(0, 10));
        assertThat(breaches.getTotalElements()).isEqualTo(1);
        assertThat(breaches.getContent().getFirst().ticketNumber()).isEqualTo("T-100");
        assertThat(breaches.getContent().getFirst().slaType()).isEqualTo("RESOLUTION");
    }
}
