package com.br.document.client;

import java.time.Instant;

/** 앱이 S3에서 파일을 직접 받는 주소와 만료 시각. API 응답의 url, urlExpiresAt에 쓴다. */
public record PresignedUrl(
        String url,
        Instant expiresAt
) {
}
