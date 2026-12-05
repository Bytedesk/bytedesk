/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2026-12-01 20:34:00
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM –
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license.
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE
 *  contact: 270580156@qq.com
 * Copyright (c) 2026 by bytedesk.com, All Rights Reserved.
 */
/**
 * Zhipuai voice package: voice cloning (音色复刻) via the Zhipuai open platform.
 *
 * 智谱 音色复刻（Voice Clone）子包，负责基于示例音频复刻自定义音色、查询音色列表以及删除音色，
 * 适用于智能客服语音导航、外呼 TTS、数字人播报等需要品牌专属音色的场景。
 *
 * <p>
 * z-ai-sdk（0.3.5）尚未封装音色复刻相关接口，因此本包通过 {@code RestClient} 直接调用
 * <pre>
 * POST {base-url}/voice/clone
 * GET  {base-url}/voice/list
 * POST {base-url}/voice/delete
 * </pre>
 * base-url / api-key 复用 {@code spring.ai.zhipuai.base-url} / {@code spring.ai.zhipuai.api-key}。
 * </p>
 *
 * https://docs.bigmodel.cn/api-reference/模型-api/音色复刻
 * https://docs.bigmodel.cn/api-reference/模型-api/音色列表
 * https://docs.bigmodel.cn/api-reference/模型-api/删除音色
 *
 * @author bytedesk.com
 */
@NullMarked
package com.bytedesk.ai.provider.zhipuai.voice;

import org.jspecify.annotations.NullMarked;
