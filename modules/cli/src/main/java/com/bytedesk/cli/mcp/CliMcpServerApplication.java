package com.bytedesk.cli.mcp;

import java.io.OutputStream;
import java.io.PrintStream;
import java.util.Map;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.context.annotation.Bean;

import com.bytedesk.cli.command.TicketQueryService;
import com.bytedesk.cli.core.BytedeskCli;
import com.bytedesk.cli.core.CliContext;
import com.bytedesk.cli.core.CommandRegistry;
import com.bytedesk.cli.core.FileCliConfigStore;

@SpringBootApplication(exclude = DataSourceAutoConfiguration.class)
public class CliMcpServerApplication {

	public static void main(String[] args) {
		SpringApplication application = new SpringApplication(CliMcpServerApplication.class);
		application.setDefaultProperties(Map.of(
			"logging.config", "classpath:logback-cli-mcp.xml",
			"spring.ai.mcp.server.enabled", "true",
			"spring.ai.mcp.server.stdio", "true",
			"spring.ai.mcp.server.type", "SYNC",
			"spring.ai.mcp.server.name", "bytedesk-cli-ticket-tools",
			"spring.ai.mcp.server.version", BytedeskCli.resolveVersion(CliMcpServerApplication.class),
			"spring.main.banner-mode", "off",
			"spring.main.web-application-type", "none"));
		application.run(args);
	}

	@Bean
	TicketQueryService ticketQueryService() {
		return new TicketQueryService();
	}

	@Bean
	CliContext ticketCliContext() {
		return new CliContext(
			"bytedesk",
			BytedeskCli.resolveVersion(CliMcpServerApplication.class),
			CliContext.OutputMode.JSON,
			new PrintStream(OutputStream.nullOutputStream()),
			System.err,
			new FileCliConfigStore(),
			new CommandRegistry());
	}

	@Bean
	TicketQueryMcpTools ticketQueryMcpTools(TicketQueryService queryService, CliContext context) {
		return new TicketQueryMcpTools(queryService, context);
	}
}
