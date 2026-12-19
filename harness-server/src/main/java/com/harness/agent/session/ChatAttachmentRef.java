package com.harness.agent.session;

/** 聊天请求和轨迹中的附件引用。 */
public record ChatAttachmentRef(
        String attachmentId,
        String name,
        String mimeType,
        long size,
        String relativePath) {}
