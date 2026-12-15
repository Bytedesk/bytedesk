package com.bytedesk.cli.mcp;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.springframework.ai.mcp.annotation.McpTool;

class TicketQueryMcpToolsTest {

	@Test
	void exposesOnlyTicketQueryTools() {
		Set<String> exposedToolNames = Arrays.stream(TicketQueryMcpTools.class.getDeclaredMethods())
			.map(method -> method.getAnnotation(McpTool.class))
			.filter(Objects::nonNull)
			.map(tool -> tool.name())
			.collect(Collectors.toSet());

		assertEquals(Set.of("ticket_query_by_uid", "ticket_query_by_org", "ticket_query_by_user"), exposedToolNames);
	}
}
