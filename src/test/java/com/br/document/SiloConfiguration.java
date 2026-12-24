package com.br.document;

import com.br.document.config.StorageProperties;
import java.util.List;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.containers.MinIOContainer;
import org.testcontainers.utility.DockerImageName;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.BucketVersioningStatus;

/** 테스트용 S3. DB만 쓰는 @DataJpaTest에는 S3Client 빈이 없어서 TestcontainersConfiguration과 나눠 둔다. */
@TestConfiguration(proxyBeanMethods = false)
public class SiloConfiguration {

    // Silo는 MinIO를 이어받은 S3 호환 저장소라 MinIO 모듈로 띄운다
    @Bean
    MinIOContainer siloContainer() {
        return new MinIOContainer(DockerImageName.parse("pgsty/silo:RELEASE.2026-12-07T07-00-00Z")
                .asCompatibleSubstituteFor("minio/minio"));
    }

    @Bean
    DynamicPropertyRegistrar storageProperties(MinIOContainer silo) {
        return registry -> {
            registry.add("br.storage.endpoint", silo::getS3URL);
            registry.add("br.storage.bucket", () -> "contracts");
            registry.add("br.storage.signature-bucket", () -> "signatures");
            registry.add("br.storage.access-key", silo::getUserName);
            registry.add("br.storage.secret-key", silo::getPassword);
        };
    }

    // 운영 버킷처럼 버전 관리를 켠다
    @Bean
    ApplicationRunner createBuckets(S3Client s3Client, StorageProperties properties) {
        return args -> List.of(properties.bucket(), properties.signatureBucket()).forEach(bucket -> {
            s3Client.createBucket(request -> request.bucket(bucket));
            s3Client.putBucketVersioning(request -> request.bucket(bucket)
                    .versioningConfiguration(versioning -> versioning.status(BucketVersioningStatus.ENABLED)));
        });
    }
}
