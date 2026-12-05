/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-04
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 *  联系：270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
package com.bytedesk.core.upload;

import java.io.InputStream;

/**
 * 病毒扫描扩展点。社区版无默认实现；企业版可接入 ClamAV 或云内容安全服务。
 *
 * 仅当 bytedesk.upload.security.enable-virus-scan=true 且存在实现 Bean 时才会扫描；
 * 扫描器缺失、超时或抛出异常时上传必须失败（fail-closed），不能静默放行。
 */
public interface UploadVirusScanner {

    /**
     * 扫描输入流
     *
     * @param inputStream 文件内容（调用方负责 mark/reset，实现方不应关闭流）
     * @param fileName     校验后的安全文件名
     * @return null 表示干净，否则返回威胁描述（用于审计日志）
     */
    String scan(InputStream inputStream, String fileName);
}
