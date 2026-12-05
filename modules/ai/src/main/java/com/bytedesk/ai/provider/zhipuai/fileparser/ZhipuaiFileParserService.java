package com.bytedesk.ai.provider.zhipuai.fileparser;

import java.io.IOException;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.MultipartBodyBuilder;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import com.bytedesk.ai.provider.zhipuai.ZhipuaiUrlUtils;

@Service
public class ZhipuaiFileParserService {

    private static final Set<String> ASYNC_TOOLS = Set.of("lite", "expert", "prime");
    private static final Set<String> FILE_TYPES = Set.of("PDF", "DOCX", "DOC", "XLS", "XLSX", "PPT", "PPTX",
            "PNG", "JPG", "JPEG", "CSV", "TXT", "MD", "HTML", "BMP", "GIF", "WEBP", "HEIC", "EPS",
            "ICNS", "IM", "PCX", "PPM", "TIFF", "XBM", "HEIF", "JP2");
    private static final Set<String> RESULT_FORMATS = Set.of("text", "download_link");

    private final RestClient restClient;
    private final String apiKey;

    public ZhipuaiFileParserService(RestClient.Builder builder,
            @Value("${spring.ai.zhipuai.base-url:}") String baseUrl,
            @Value("${spring.ai.zhipuai.api-key:}") String apiKey) {
        this.apiKey = apiKey;
        this.restClient = builder.clone().baseUrl(ZhipuaiUrlUtils.normalizeBaseUrl(baseUrl)).build();
    }

    public boolean isAvailable() {
        return StringUtils.hasText(apiKey);
    }

    public ZhipuaiFileParserCreateResponse create(Resource file, String filename, String toolType, String fileType) {
        Assert.hasText(toolType, "tool_type must not be blank");
        Assert.isTrue(ASYNC_TOOLS.contains(toolType), "tool_type must be lite, expert or prime");
        ZhipuaiFileParserCreateResponse response = upload("files/parser/create", file, filename, toolType, fileType,
                ZhipuaiFileParserCreateResponse.class);
        if (!Boolean.TRUE.equals(response.success())) {
            throw new IllegalStateException("Zhipuai file parser task creation failed: " + response.message());
        }
        if (!StringUtils.hasText(response.taskId())) {
            throw new IllegalStateException("Zhipuai file parser did not return a task ID");
        }
        return response;
    }

    public ZhipuaiFileParserResultResponse parseSync(Resource file, String filename, String fileType) {
        return requireResult(upload("files/parser/sync", file, filename, "prime-sync", fileType,
                ZhipuaiFileParserResultResponse.class));
    }

    public ZhipuaiFileParserResultResponse result(String taskId, String formatType) {
        Assert.hasText(taskId, "task ID must not be blank");
        Assert.hasText(formatType, "format_type must not be blank");
        Assert.isTrue(RESULT_FORMATS.contains(formatType), "format_type must be text or download_link");
        requireAvailable();
        return requireResult(restClient.get().uri("files/parser/result/{taskId}/{formatType}", taskId, formatType)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .retrieve().body(ZhipuaiFileParserResultResponse.class));
    }

    private <T> T upload(String path, Resource file, String filename, String toolType, String fileType,
            Class<T> responseType) {
        Assert.notNull(file, "file must not be null");
        Assert.hasText(filename, "filename must not be blank");
        if (fileType != null) {
            Assert.isTrue(FILE_TYPES.contains(fileType) || ("prime-sync".equals(toolType) && "WPS".equals(fileType)),
                    "unsupported file_type");
        }
        try {
            Assert.isTrue(file.contentLength() > 0, "file must not be empty");
        } catch (IOException e) {
            throw new IllegalArgumentException("file is not readable", e);
        }
        requireAvailable();
        MultipartBodyBuilder body = new MultipartBodyBuilder();
        body.part("file", file, MediaType.APPLICATION_OCTET_STREAM).filename(filename);
        body.part("tool_type", toolType);
        if (fileType != null) {
            body.part("file_type", fileType);
        }
        T response = restClient.post().uri(path).header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .contentType(MediaType.MULTIPART_FORM_DATA).body(body.build()).retrieve().body(responseType);
        if (response == null) {
            throw new IllegalStateException("Zhipuai file parser returned an empty response");
        }
        return response;
    }

    private static ZhipuaiFileParserResultResponse requireResult(ZhipuaiFileParserResultResponse response) {
        if (response == null || !StringUtils.hasText(response.status()) || !StringUtils.hasText(response.taskId())) {
            throw new IllegalStateException("Zhipuai file parser returned an invalid result");
        }
        return response;
    }

    private void requireAvailable() {
        if (!isAvailable()) {
            throw new IllegalStateException("Zhipuai api key is not configured");
        }
    }
}
