package com.bytedesk.core.exception;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.bytedesk.core.exception.handler.GlobalExceptionHandler;
import com.bytedesk.core.exception.handler.JsonResultExceptionHandler;
import com.bytedesk.core.exception.handler.RetryableExceptionHandler;
import com.bytedesk.core.exception.handler.StringCodeExceptionHandler;

class ApiExceptionAdviceMvcTest {
    private MockMvc mvc;

    record Request(String value) {}

    @RestController
    @StringCodeExceptionHandler.Enabled
    static class StringController {
        @GetMapping("/string")
        void fail() { throw new ApiException(404, "MISSING", "missing"); }

        @PostMapping("/string")
        void input(@RequestBody Request request) {}
    }

    @RestController
    @RetryableExceptionHandler.Enabled
    static class RetryableController {
        @GetMapping("/retryable")
        void fail() { throw new ApiException(503, "BUSY", "busy", true); }

        @PostMapping("/retryable")
        void input(@RequestBody Request request) {}

        @GetMapping("/retryable/unexpected")
        void unexpected() { throw new IllegalStateException("boom"); }
    }

    @RestController
    @JsonResultExceptionHandler.Enabled
    static class JsonController {
        @GetMapping("/json")
        void fail() { throw new IllegalStateException("boom"); }

        @PostMapping("/json")
        void input(@RequestBody Request request) {}
    }

    @BeforeEach
    void setup() {
        mvc = MockMvcBuilders.standaloneSetup(new StringController(), new RetryableController(), new JsonController())
                .setControllerAdvice(new StringCodeExceptionHandler(), new RetryableExceptionHandler(),
                        new JsonResultExceptionHandler(), new GlobalExceptionHandler())
                .build();
    }

    @Test
    void stringAndRetryableContractsRemainDistinct() throws Exception {
        mvc.perform(get("/string")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MISSING"))
                .andExpect(jsonPath("$.retryable").doesNotExist());
        mvc.perform(get("/retryable")).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("BUSY"))
                .andExpect(jsonPath("$.retryable").value(true));
        mvc.perform(get("/retryable/unexpected")).andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value("boom"));
    }

    @Test
    void malformedRequestsKeepEachContract() throws Exception {
        mvc.perform(post("/string").contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        mvc.perform(post("/retryable").contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("BAD_REQUEST"))
                .andExpect(jsonPath("$.message").value("请求参数有误"))
                .andExpect(jsonPath("$.retryable").value(false));
        mvc.perform(post("/json").contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("请求格式或参数不合法"));
        mvc.perform(get("/json")).andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value(500));
    }
}
