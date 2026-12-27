package com.br.document.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.URI;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.exception.ApiCallTimeoutException;
import software.amazon.awssdk.services.s3.S3Client;

class StorageConfigTest {

    // 실제 application.yaml을 읽는다
    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withUserConfiguration(StorageConfig.class);

    @ParameterizedTest
    @CsvSource({"STORAGE_BUCKET, 'bucket'", "STORAGE_SIGNATURE_BUCKET, 'signatureBucket'"})
    void 버킷_이름이_하나라도_없으면_서버가_시작할_때_멈춘다(String missing, String field) {
        contextRunner.withPropertyValues("STORAGE_BUCKET=test-bucket", "STORAGE_SIGNATURE_BUCKET=test-signatures", missing + "=")
                .run(context -> assertThat(context).hasFailed()
                        .getFailure().rootCause().hasMessageContaining("on field '" + field + "'"));
    }

    @Test
    void endpoint와_계정이_없으면_AWS_주소와_SDK_기본_자격_증명을_쓴다() {
        contextRunner.withPropertyValues("STORAGE_BUCKET=test-bucket", "STORAGE_SIGNATURE_BUCKET=test-signatures")
                .run(context -> {
                    var client = context.getBean(S3Client.class).serviceClientConfiguration();
                    assertThat(client.endpointOverride()).isEmpty();
                    assertThat(client.credentialsProvider()).isInstanceOf(DefaultCredentialsProvider.class);
                });
    }

    @Test
    void local_프로필은_Silo_주소와_설정에_적힌_계정을_쓴다() {
        contextRunner.withPropertyValues("spring.profiles.active=local")
                .run(context -> {
                    var client = context.getBean(S3Client.class).serviceClientConfiguration();
                    assertThat(client.endpointOverride()).contains(URI.create("http://localhost:9000"));
                    assertThat(client.credentialsProvider()).isInstanceOf(StaticCredentialsProvider.class);
                });
    }

    @Test
    @Timeout(10)
    void S3가_연결만_받고_답하지_않으면_시간_초과로_끊는다() throws IOException {
        try (ServerSocket silent = new ServerSocket(0)) {
            contextRunner.withPropertyValues("spring.profiles.active=local",
                            "br.storage.endpoint=http://localhost:" + silent.getLocalPort())
                    .run(context -> assertThatThrownBy(() -> context.getBean(S3Client.class).listBuckets())
                            .isInstanceOf(ApiCallTimeoutException.class));
        }
    }
}
