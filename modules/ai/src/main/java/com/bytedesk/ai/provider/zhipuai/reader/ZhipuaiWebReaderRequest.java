package com.bytedesk.ai.provider.zhipuai.reader;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ZhipuaiWebReaderRequest(
        String url,
        Integer timeout,
        @JsonProperty("no_cache") Boolean noCache,
        @JsonProperty("return_format") String returnFormat,
        @JsonProperty("retain_images") Boolean retainImages,
        @JsonProperty("no_gfm") Boolean noGfm,
        @JsonProperty("keep_img_data_url") Boolean keepImgDataUrl,
        @JsonProperty("with_images_summary") Boolean withImagesSummary,
        @JsonProperty("with_links_summary") Boolean withLinksSummary) {
}
