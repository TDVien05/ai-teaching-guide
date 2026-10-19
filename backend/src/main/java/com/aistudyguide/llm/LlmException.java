package com.aistudyguide.llm;

/**
 * Lỗi khi gọi LLM/embedding. {@code detail} chỉ chứa thông tin kỹ thuật an toàn (HTTP status...),
 * không bao giờ chứa prompt hay nội dung response.
 */
public class LlmException extends RuntimeException {

    public enum Kind {
        NOT_CONFIGURED, QUOTA_EXCEEDED, TIMEOUT, RATE_LIMITED, PROVIDER_ERROR, AUTH_ERROR,
        INSUFFICIENT_CREDITS, MODEL_UNAVAILABLE, BAD_REQUEST, BAD_RESPONSE
    }

    private final Kind kind;

    public LlmException(Kind kind, String detail) {
        super(kind + (detail == null ? "" : ": " + detail));
        this.kind = kind;
    }

    public Kind getKind() {
        return kind;
    }

    public boolean isTransient() {
        return kind == Kind.TIMEOUT || kind == Kind.RATE_LIMITED || kind == Kind.PROVIDER_ERROR;
    }
}
