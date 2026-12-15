package com.bytedesk.cli.mcp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ansi.AnsiOutput;
import org.springframework.boot.logging.LoggingInitializationContext;
import org.springframework.boot.logging.LoggingSystem;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

class LoggingIsolationTest {

	@Test
	void cliDependencyDoesNotOverrideServerLogging() throws Exception {
		Result result = runProbe();
		assertTrue(result.stdout().contains("\u001b["));
		assertTrue(result.stdout().contains("LOGGING_PROBE"));
		assertFalse(result.stderr().contains("LOGGING_PROBE"));
	}

	@Test
	void mcpLoggingKeepsStdoutFreeForProtocolMessages() throws Exception {
		Result result = runProbe("classpath:logback-cli-mcp.xml");
		assertFalse(result.stdout().contains("LOGGING_PROBE"));
		assertTrue(result.stderr().contains("LOGGING_PROBE"));
	}

	private Result runProbe(String... config) throws Exception {
		String javaExecutable = Path.of(System.getProperty("java.home"), "bin", "java").toString();
		String classpath = System.getProperty("surefire.test.class.path", System.getProperty("java.class.path"));
		var command = new ArrayList<>(List.of(javaExecutable, "-cp", classpath, Probe.class.getName()));
		command.addAll(List.of(config));
		Process process = new ProcessBuilder(command).start();
		if (!process.waitFor(15, TimeUnit.SECONDS)) {
			process.destroyForcibly();
			throw new AssertionError("logging probe timed out");
		}
		String stdout = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
		String stderr = new String(process.getErrorStream().readAllBytes(), StandardCharsets.UTF_8);
		assertEquals(0, process.exitValue(), stderr);
		return new Result(stdout, stderr);
	}

	private record Result(String stdout, String stderr) {
	}

	public static class Probe {
		public static void main(String[] args) {
			var environment = new StandardEnvironment();
			environment.getPropertySources().addFirst(new MapPropertySource("test", Map.of(
				"logging.pattern.console", "%clr(%5p) %clr(%logger){cyan} : %msg%n")));
			AnsiOutput.setEnabled(AnsiOutput.Enabled.ALWAYS);
			LoggingSystem logging = LoggingSystem.get(Probe.class.getClassLoader());
			logging.beforeInitialize();
			logging.getSystemProperties(environment).apply();
			logging.initialize(new LoggingInitializationContext(environment), args.length == 0 ? null : args[0], null);
			LoggerFactory.getLogger(Probe.class).info("LOGGING_PROBE");
			logging.cleanUp();
		}
	}
}
