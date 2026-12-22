package com.br.document.config;

import java.time.Duration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/** S3에 넣는 S3Client와 presigned 주소를 만드는 S3Presigner를 같은 설정으로 만든다. */
@Configuration
@EnableConfigurationProperties(StorageProperties.class)
public class StorageConfig {

    // SDK 재시도까지 합친 시간. 차용증 PDF를 5초 안에서 다시 만들어 볼 수 있게(INT-DOC-05) 짧게 둔다
    private static final Duration CALL_TIMEOUT = Duration.ofSeconds(2);

    @Bean
    S3Client s3Client(StorageProperties properties) {
        return S3Client.builder()
                .region(Region.of(properties.region()))
                .endpointOverride(properties.endpoint())
                .forcePathStyle(usesPathStyle(properties))
                .credentialsProvider(credentials(properties))
                .overrideConfiguration(override -> override.apiCallTimeout(CALL_TIMEOUT))
                .build();
    }

    @Bean
    S3Presigner s3Presigner(StorageProperties properties) {
        return S3Presigner.builder()
                .region(Region.of(properties.region()))
                .endpointOverride(properties.endpoint())
                .serviceConfiguration(S3Configuration.builder()
                        .pathStyleAccessEnabled(usesPathStyle(properties))
                        .build())
                .credentialsProvider(credentials(properties))
                .build();
    }

    // Silo는 버킷 이름을 호스트(contracts.localhost)가 아니라 경로(localhost:9000/contracts)로 받는다
    private static boolean usesPathStyle(StorageProperties properties) {
        return properties.endpoint() != null;
    }

    private static AwsCredentialsProvider credentials(StorageProperties properties) {
        if (properties.accessKey() == null) {
            return DefaultCredentialsProvider.builder().build();
        }
        return StaticCredentialsProvider.create(
                AwsBasicCredentials.create(properties.accessKey(), properties.secretKey()));
    }
}
