/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2024-01-23 07:53:01
 * @LastEditors: jackning 270580156@qq.com
 * @LastEditTime: 2025-03-24 22:56:40
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM – 
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license. 
 *  仅支持企业内部员工自用，严禁用于销售、二次销售或者部署SaaS方式销售 
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE 
 *  contact: 270580156@qq.com 
 *  联系：270580156@qq.com
 * Copyright (c) 2024 by bytedesk.com, All Rights Reserved. 
 */
package com.bytedesk.starter.controller;

import java.util.Collections;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.message.MessageProtobuf;
import com.bytedesk.core.uid.utils.NetUtils;
import com.bytedesk.core.utils.JsonResult;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;

/**
 * for testing api
 * http://127.0.0.1:9003/swagger-ui/index.html
 */
@Slf4j
@Tag(name = "hello - 测试")
@RestController
@RequestMapping("/hello")
public class HelloMvcController {

	Counter visitCounter;

	private final BytedeskProperties bytedeskProperties;

	public HelloMvcController(MeterRegistry registry, BytedeskProperties bytedeskProperties) {
		this.bytedeskProperties = bytedeskProperties;
		visitCounter = Counter.builder("visit_counter")
				.description("Number of visits to the site")
				.register(registry);
	}

	private boolean isDebugDisabled() {
		return !Boolean.TRUE.equals(bytedeskProperties.getDebug());
	}

	private ResponseEntity<?> debugDisabledResponse() {
		return ResponseEntity.ok(JsonResult.error("Service is not available"));
	}

	// http://127.0.0.1:9003/hello
	@GetMapping("")
	@Operation(summary = "hello world test")
	public ResponseEntity<?> greeting() {
		if (isDebugDisabled()) {
			return debugDisabledResponse();
		}
		visitCounter.increment();
		log.error("log error");
		log.warn("log warn");
		log.info("log info");
		log.debug("log debug");
		log.trace("log trace");
		return ResponseEntity.ok(Collections.singletonMap("message", "Hello, World"));
	}

	// http://127.0.0.1:9003/hello/visits
	@GetMapping("/visits")
	public ResponseEntity<?> visitCount() {
		if (isDebugDisabled()) {
			return debugDisabledResponse();
		}
		visitCounter.increment();
		return ResponseEntity.ok(JsonResult.success("visitor counts", visitCounter.count()));
	}

	/**
	 * 设置session
	 * 
	 * @param request
	 * @return
	 */
	@GetMapping("/set/session")
	public ResponseEntity<?> setSession(HttpServletRequest request, @RequestParam(value = "uid") final String uid) {
		if (isDebugDisabled()) {
			return debugDisabledResponse();
		}
		request.getSession().setAttribute("uid", uid);
		return ResponseEntity.ok(request.getSession().getAttribute("uid"));
	}

	/**
	 * 获取session
	 * 
	 * @param request
	 * @return
	 */
	@GetMapping("/get/session")
	public ResponseEntity<?> getSession(HttpServletRequest request) {
		if (isDebugDisabled()) {
			return debugDisabledResponse();
		}
		return ResponseEntity.ok(request.getSession().getAttribute("uid"));
	}

	/**
	 * get server host ip
	 * http://127.0.0.1:9003/hello/host
	 * 
	 * @return
	 */
	@GetMapping("/host")
	public ResponseEntity<?> getHost() {
		if (isDebugDisabled()) {
			return debugDisabledResponse();
		}
		String host = NetUtils.getLocalAddress();
		return ResponseEntity.ok(JsonResult.success("host", host));
	}

	@GetMapping("/user")
	@PreAuthorize("hasRole('USER') or hasRole('ADMIN') or hasRole('SUPER')")
	public ResponseEntity<?> userAccess() {
		if (isDebugDisabled()) {
			return debugDisabledResponse();
		}
		return ResponseEntity.ok("User Content.");
	}

	@GetMapping("/admin")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<?> moderatorAccess() {
		if (isDebugDisabled()) {
			return debugDisabledResponse();
		}
		return ResponseEntity.ok("Admin Board.");
	}

	@GetMapping("/super")
	@PreAuthorize("hasRole('SUPER')")
	public ResponseEntity<?> superAccess() {
		if (isDebugDisabled()) {
			return debugDisabledResponse();
		}
		return ResponseEntity.ok("Super Board.");
	}

	// http://127.0.0.1:9003/hello/callback
	@PostMapping("/callback")
	public ResponseEntity<?> getCallback(@RequestBody String requestBody) {
		if (isDebugDisabled()) {
			return debugDisabledResponse();
		}
		log.info("hello callback {}", requestBody);
		return ResponseEntity.ok(JsonResult.success("callback", requestBody));
	}

	// http://127.0.0.1:9003/hello/local/time
	@GetMapping("/local/time")
	public ResponseEntity<?> getExampleMessage() {
		if (isDebugDisabled()) {
			return debugDisabledResponse();
		}
		MessageProtobuf message = new MessageProtobuf();
		message.setContent("Hello, World!");
		return ResponseEntity.ok(message);
	}

	// https://spring.io/guides/gs/rest-service-cors
	// private static final String template = "Hello, %s!";
	// private final AtomicLong counter = new AtomicLong();

	// // http://127.0.0.1:9003/greeting
	// @CrossOrigin(origins = "http://127.0.0.1:9000")
	// @GetMapping("/greeting")
	// public Greeting greeting(@RequestParam(required = false, defaultValue =
	// "World") String name) {
	// log.info("==== get greeting ====");
	// return new Greeting(counter.incrementAndGet(), String.format(template,
	// name));
	// }

	// // http://127.0.0.1:9003/greeting-javaconfig
	// @GetMapping("/greeting-javaconfig")
	// public Greeting greetingWithJavaconfig(@RequestParam(required = false,
	// defaultValue = "World") String name) {
	// log.info("==== in greeting ====");
	// return new Greeting(counter.incrementAndGet(), String.format(template,
	// name));
	// }

}
