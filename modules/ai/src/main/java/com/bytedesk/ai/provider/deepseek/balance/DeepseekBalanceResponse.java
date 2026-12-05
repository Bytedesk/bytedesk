/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-02 11:30:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.ai.provider.deepseek.balance;

import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;

/**
 * DeepSeek 余额查询响应
 * https://api-docs.deepseek.com/zh-cn/api/get-user-balance/
 *
 * <pre>
 * {
 *   "is_available": true,
 *   "balance_infos": [
 *     {"currency": "CNY", "total_balance": "110.00", "granted_balance": "10.00", "topped_up_balance": "100.00"}
 *   ]
 * }
 * </pre>
 * 官方金额字段为<b>字符串</b>（如 "110.00"），这里保持字符串不做数值解析，避免精度 / 格式损失。
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class DeepseekBalanceResponse {

    /** 当前账户是否有余额可供 API 调用 */
    @JsonProperty("is_available")
    private Boolean isAvailable;

    /** 各币种余额信息 */
    @JsonProperty("balance_infos")
    private List<BalanceInfo> balanceInfos = new ArrayList<>();

    /**
     * 单个币种的余额明细。
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class BalanceInfo {

        /** 货币：CNY / USD */
        private String currency;

        /** 总的可用余额，包括赠金和充值余额 */
        @JsonProperty("total_balance")
        private String totalBalance;

        /** 未过期的赠金余额 */
        @JsonProperty("granted_balance")
        private String grantedBalance;

        /** 充值余额 */
        @JsonProperty("topped_up_balance")
        private String toppedUpBalance;
    }
}
