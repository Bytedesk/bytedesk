/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2025-02-25 09:52:34
 * @LastEditors: jackning 270580156@qq.com
 * @LastEditTime: 2025-03-20 17:00:07
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM – 
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license. 
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE 
 *  contact: 270580156@qq.com 
 * 
 * Copyright (c) 2025 by bytedesk.com, All Rights Reserved. 
 */
package com.bytedesk.marketing.blog;

import org.springframework.stereotype.Component;

import com.bytedesk.core.config.BytedeskEventPublisher;
import com.bytedesk.marketing.blog.event.BlogCreateEvent;
import com.bytedesk.marketing.blog.event.BlogDeleteEvent;
import com.bytedesk.marketing.blog.event.BlogUpdateEvent;
import com.bytedesk.core.utils.AfterCommit;
import com.bytedesk.core.utils.ApplicationContextHolder;

import jakarta.persistence.PostPersist;
import jakarta.persistence.PostUpdate;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
public class BlogEntityListener {

    @PostPersist
    public void onPostPersist(BlogEntity blog) {
        log.info("onPostPersist: {}", blog);
        BytedeskEventPublisher bytedeskEventPublisher = ApplicationContextHolder.getBean(BytedeskEventPublisher.class);
        // 事件由 @Async 监听器处理，需等事务提交后再发布，否则监听器按 uid 查库时数据尚不可见
        AfterCommit.run(() -> bytedeskEventPublisher.publishEvent(new BlogCreateEvent(blog)));
    }

    @PostUpdate
    public void onPostUpdate(BlogEntity blog) {
        log.info("onPostUpdate: {}", blog);
        BytedeskEventPublisher bytedeskEventPublisher = ApplicationContextHolder.getBean(BytedeskEventPublisher.class);
        AfterCommit.run(() -> {
            if (blog.isDeleted()) {
                bytedeskEventPublisher.publishEvent(new BlogDeleteEvent(blog));
            } else {
                bytedeskEventPublisher.publishEvent(new BlogUpdateEvent(blog));
            }
        });
    }
    
}
