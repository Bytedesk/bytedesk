package com.bytedesk.cli.command;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import com.bytedesk.cli.core.CliContext;
import com.bytedesk.cli.core.HttpApiClient;
import com.bytedesk.cli.core.JsonParser;
import com.bytedesk.cli.core.Jsons;

public class TicketQueryService {

	private final HttpApiClient apiClient;

	public TicketQueryService() {
		this(new HttpApiClient());
	}

	TicketQueryService(HttpApiClient apiClient) {
		this.apiClient = apiClient;
	}

	public Map<String, Object> queryByUid(CliContext context, String uid, String orgUid) {
		if (uid == null || uid.isBlank()) {
			throw new IllegalArgumentException("Ticket uid is required.");
		}
		Map<String, String> query = new LinkedHashMap<>();
		query.put("uid", uid);
		if (orgUid != null && !orgUid.isBlank()) {
			query.put("orgUid", orgUid);
		}
		Map<String, Object> response = apiClient.get(context, "/api/v1/ticket/query/uid", query, true);
		return requireDataObject(response);
	}

	public Map<String, Object> queryByOrg(CliContext context, String requestJson) {
		Map<String, String> query = parseRequest(requestJson);
		Map<String, Object> response = apiClient.get(context, "/api/v1/ticket/query/org", query, true);
		return requireDataObject(response);
	}

	public Map<String, Object> queryByUser(CliContext context, String requestJson) {
		Map<String, String> query = parseRequest(requestJson);
		Map<String, Object> response = apiClient.get(context, "/api/v1/ticket/query/user", query, true);
		return requireDataObject(response);
	}

	private Map<String, Object> requireDataObject(Map<String, Object> response) {
		Object data = response.get("data");
		if (!(data instanceof Map<?, ?>)) {
			throw new IllegalStateException("Ticket query returned an invalid response.");
		}
		return Jsons.object(data);
	}

	private Map<String, String> parseRequest(String requestJson) {
		if (requestJson == null || requestJson.isBlank()) {
			throw new IllegalArgumentException("TicketRequest JSON is required.");
		}
		Object parsed = JsonParser.parse(requestJson);
		if (!(parsed instanceof Map<?, ?> request)) {
			throw new IllegalArgumentException("TicketRequest must be a JSON object.");
		}
		Map<String, String> query = new LinkedHashMap<>();
		for (Map.Entry<?, ?> entry : request.entrySet()) {
			Object value = entry.getValue();
			if (value == null) {
				continue;
			}
			if (!(value instanceof String || value instanceof Number || value instanceof Boolean)) {
				throw new IllegalArgumentException("TicketRequest query fields must contain scalar values.");
			}
			String normalizedKey = String.valueOf(entry.getKey()).toLowerCase(Locale.ROOT);
			if (normalizedKey.startsWith("visibility")
					|| ("channel".equals(normalizedKey) && "WEB_ADMIN".equalsIgnoreCase(String.valueOf(value)))
					|| ("superuser".equals(normalizedKey) && Boolean.parseBoolean(String.valueOf(value)))) {
				throw new IllegalArgumentException("TicketRequest cannot override server-side visibility or administrator scope.");
			}
			query.put(String.valueOf(entry.getKey()), String.valueOf(value));
		}
		return query;
	}
}
