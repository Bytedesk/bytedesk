package com.bytedesk.cli.mcp;

import java.util.Map;

import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;

import com.bytedesk.cli.command.TicketQueryService;
import com.bytedesk.cli.core.CliContext;

public class TicketQueryMcpTools {

	private final TicketQueryService queryService;
	private final CliContext context;

	public TicketQueryMcpTools(TicketQueryService queryService, CliContext context) {
		this.queryService = queryService;
		this.context = context;
	}

	@McpTool(name = "ticket_query_by_uid", description = "Fetch a single ticket by its unique ticket uid. "
			+ "Returns the ticket record (title, status, priority, assignee and related fields) for the current "
			+ "authenticated organization. Use this tool when you already know the exact ticket uid and need that "
			+ "one ticket, rather than searching for a list of tickets.")
	public Map<String, Object> ticketQueryByUid(
			@McpToolParam(description = "Unique identifier of the ticket to fetch", required = true) String uid,
			@McpToolParam(description = "Organization uid that owns the ticket; optional, defaults to the current organization", required = false) String orgUid) {
		return queryService.queryByUid(context, uid, orgUid);
	}

	@McpTool(name = "ticket_query_by_org", description = "Search the tickets of an organization using a TicketRequest JSON filter. "
			+ "The JSON object holds scalar query fields such as uid, status, priority, assignee, reporter and "
			+ "keyword, which are forwarded as query parameters. Use this tool when you need a list of tickets "
			+ "scoped to the whole organization instead of a single known ticket.")
	public Map<String, Object> ticketQueryByOrg(
			@McpToolParam(description = "Serialized TicketRequest JSON object whose scalar fields are used as query filters", required = true) String requestJson) {
		return queryService.queryByOrg(context, requestJson);
	}

	@McpTool(name = "ticket_query_by_user", description = "Search the tickets reported by or assigned to the current user using a TicketRequest JSON filter. "
			+ "The JSON object holds scalar query fields such as uid, status, priority, assignee, reporter and "
			+ "keyword, which are forwarded as query parameters. Use this tool when the question is about the "
			+ "current user's own tickets rather than tickets across the organization.")
	public Map<String, Object> ticketQueryByUser(
			@McpToolParam(description = "Serialized TicketRequest JSON object whose scalar fields are used as query filters", required = true) String requestJson) {
		return queryService.queryByUser(context, requestJson);
	}
}
