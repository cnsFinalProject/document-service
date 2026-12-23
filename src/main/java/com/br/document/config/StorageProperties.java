package com.br.document.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.net.URI;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * 차용증 PDF를 넣는 S3 설정.
 * endpoint와 계정은 로컬과 테스트의 Silo에 붙을 때만 있다. 비어 있으면 AWS S3와 SDK 기본 자격 증명(EKS는 Pod Identity)을 쓴다.
 */
@Validated
@ConfigurationProperties(prefix = "br.storage")
public record StorageProperties(
        @NotBlank String bucket,
        @NotBlank String region,
        @NotNull Duration presignTtl,
        URI endpoint,
        String accessKey,
        String secretKey
) {
}
