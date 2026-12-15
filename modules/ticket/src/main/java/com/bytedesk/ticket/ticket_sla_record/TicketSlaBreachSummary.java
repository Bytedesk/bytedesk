package com.bytedesk.ticket.ticket_sla_record;

import java.time.ZonedDateTime;

public record TicketSlaBreachSummary(
        String ticketNumber,
        String priority,
        String categoryUid,
        String slaType,
        ZonedDateTime dueAt,
        ZonedDateTime breachedAt,
        String status) {
}
