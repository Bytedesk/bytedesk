package com.bytedesk.ai.provider.zhipuai.embedding;

import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;

import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.util.StringUtils;


/**
 * 智谱 文本嵌入 Spring AI 适配（直连 HTTP，不依赖 z-ai-sdk）。
 *
 * <p>2026-12-02（规划 P0 SDK 替代）：底层由 {@code ZhipuAiClient.embeddings()} 换为
 * {@link ZhipuaiEmbeddingApi}；对外 {@link EmbeddingModel} 契约与 bean 名
 * {@code zhiPuAiEmbeddingModel} 不变，按 index 排序、维度默认值等行为保持原样。</p>
 */
public class ZhipuaiEmbeddingModel implements EmbeddingModel {

    private static final String DEFAULT_MODEL = "embedding-2";

    private final ZhipuaiEmbeddingApi api;

    private final String defaultModel;

    private final Integer defaultDimensions;

    public ZhipuaiEmbeddingModel(ZhipuaiEmbeddingApi api, String defaultModel, Integer defaultDimensions) {
        this.api = api;
        this.defaultModel = StringUtils.hasText(defaultModel) ? defaultModel : DEFAULT_MODEL;
        this.defaultDimensions = defaultDimensions;
    }

    @Override
    public EmbeddingResponse call(EmbeddingRequest request) {
        try {
            ZhipuaiEmbeddingModels.ZhipuaiEmbeddingRequest params = new ZhipuaiEmbeddingModels.ZhipuaiEmbeddingRequest(resolveModel(request), request.getInstructions(),
                    resolveDimensions(request));

            ZhipuaiEmbeddingModels.ZhipuaiEmbeddingResponse response = api.createEmbeddings(params);
            if (response == null || response.data() == null) {
                throw new IllegalStateException("ZhipuAI returned an empty embedding response");
            }

            List<Embedding> embeddings = response.data().stream()
                    .sorted(Comparator.comparing((ZhipuaiEmbeddingModels.ZhipuaiEmbeddingResponse.Item e) -> e.index(),
                            Comparator.nullsLast((a, b) -> a.compareTo(b))))
                    .map(item -> new Embedding(toFloatArray(item.embedding()), item.index() != null ? item.index() : 0))
                    .toList();
            return new EmbeddingResponse(embeddings);
        } catch (Exception e) {
            throw new IllegalStateException("ZhipuAI embedding call failed", e);
        }
    }

    @Override
    public float[] embed(Document document) {
        return embed(document.getText());
    }

    @Override
    public List<float[]> embed(List<String> texts) {
        return call(new EmbeddingRequest(texts, null)).getResults().stream()
                .map(e -> e.getOutput())
                .toList();
    }

    @Override
    public int dimensions() {
        return defaultDimensions != null && defaultDimensions > 0 ? defaultDimensions : EmbeddingModel.super.dimensions();
    }

    private String resolveModel(EmbeddingRequest request) {
        if (request.getOptions() != null && StringUtils.hasText(request.getOptions().getModel())) {
            return request.getOptions().getModel();
        }
        return defaultModel;
    }

    private Integer resolveDimensions(EmbeddingRequest request) {
        if (request.getOptions() != null && request.getOptions().getDimensions() != null) {
            return request.getOptions().getDimensions();
        }
        return defaultDimensions;
    }

    private float[] toFloatArray(List<Double> values) {
        float[] result = new float[values.size()];
        IntStream.range(0, values.size()).forEach(index -> result[index] = values.get(index).floatValue());
        return result;
    }
}