/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-05 10:00:00
 * @LastEditors: jackning 270580156@qq.com
 * @LastEditTime: 2026-12-05 10:00:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.moonshot.tools;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;

/**
 * Kimi 查询余额响应
 * https://platform.kimi.com/docs/api/balance
 *
 * <pre>
 * GET https://api.moonshot.cn/v1/users/me/balance
 * </pre>
 *
 * <p>
 * 当 {@code available_balance} 小于等于 0 时，调用推理 API 将返回 {@code exceeded_current_quota_error}。
 * </p>
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class MoonshotBalanceResponse {

    /** 响应码。0 表示成功 */
    private Integer code;

    /** 余额数据 */
    private BalanceData data;

    /** 状态码 */
    private String scode;

    /** 请求状态 */
    private Boolean status;

    public boolean isOk() {
        return code != null && code == 0;
    }

    /**
     * 余额数据（单位：人民币元）
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class BalanceData {

        /** 可用余额，包含现金余额和代金券余额 */
        @JsonProperty("available_balance")
        private Double availableBalance;

        /** 代金券余额，不可为负 */
        @JsonProperty("voucher_balance")
        private Double voucherBalance;

        /** 现金余额，可为负值表示欠费 */
        @JsonProperty("cash_balance")
        private Double cashBalance;
    }
}
