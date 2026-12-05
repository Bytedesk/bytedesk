/*
 * @Author: jackning 270580156@qq.com
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.core.login_log;

import com.alibaba.excel.annotation.ExcelProperty;
import com.alibaba.excel.annotation.write.style.ColumnWidth;

import lombok.Data;

/**
 * 登录/改密审计日志 Excel 导出行。
 *
 * <p>实际导出经 {@code LoginLogRestController#export} 按请求语言本地化表头，
 * 本类保留 {@code @ExcelProperty} 注解与仓库其它 *Excel 类保持风格一致。</p>
 */
@Data
public class LoginLogExcel {

    @ExcelProperty("时间")
    @ColumnWidth(20)
    private String createdAt;

    @ExcelProperty("类别")
    @ColumnWidth(10)
    private String category;

    @ExcelProperty("方式")
    @ColumnWidth(16)
    private String method;

    @ExcelProperty("结果")
    @ColumnWidth(10)
    private String result;

    @ExcelProperty("失败原因")
    @ColumnWidth(24)
    private String failReason;

    @ExcelProperty("身份标识")
    @ColumnWidth(24)
    private String identifier;

    @ExcelProperty("用户名")
    @ColumnWidth(18)
    private String username;

    @ExcelProperty("昵称")
    @ColumnWidth(16)
    private String nickname;

    @ExcelProperty("手机号")
    @ColumnWidth(18)
    private String mobile;

    @ExcelProperty("邮箱")
    @ColumnWidth(24)
    private String email;

    @ExcelProperty("IP")
    @ColumnWidth(18)
    private String ip;

    @ExcelProperty("IP归属地")
    @ColumnWidth(24)
    private String ipLocation;

    @ExcelProperty("渠道")
    @ColumnWidth(14)
    private String channel;
}
