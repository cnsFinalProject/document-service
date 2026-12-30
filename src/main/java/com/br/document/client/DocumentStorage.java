package com.br.document.client;

import com.br.document.config.StorageProperties;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectResponse;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PresignedGetObjectRequest;

/** 문서 파일을 S3에 보관한다. DB 트랜잭션 밖에서 부른다. */
@Component
@RequiredArgsConstructor
public class DocumentStorage {

    private final S3Client s3Client;
    private final S3Presigner s3Presigner;
    private final StorageProperties properties;

    /**
     * 차용증 버킷에 파일을 넣고 위치와 지문을 돌려준다. 같은 키에 다시 넣으면 덮어쓰지 않고 새 버전이 쌓인다.
     * 버킷의 버전 관리가 켜져 있어야 한다. 꺼져 있으면 옛 파일을 덮어쓴 뒤에 예외가 난다.
     * 지문을 체크섬으로 함께 보내서, 전송 중에 바뀐 파일은 S3가 거절한다.
     */
    public StoredFile put(String key, byte[] bytes, String contentType) {
        return put(properties.bucket(), key, bytes, contentType);
    }

    /** 서명 그림을 잠그지 않는 버킷에 넣는다. 다시 서명해 같은 키에 넣으면 새 버전이 쌓이고, 가장 나중 것을 쓴다. */
    public StoredFile putSignatureImage(String key, byte[] png) {
        return put(properties.signatureBucket(), key, png, "image/png");
    }

    private StoredFile put(String bucket, String key, byte[] bytes, String contentType) {
        byte[] sha256 = sha256(bytes);
        PutObjectResponse response = s3Client.putObject(request -> request
                        .bucket(bucket)
                        .key(key)
                        .contentType(contentType)
                        .checksumSHA256(Base64.getEncoder().encodeToString(sha256)),
                RequestBody.fromBytes(bytes));
        Assert.state(response.versionId() != null, "버킷의 버전 관리가 꺼져 있다");
        return new StoredFile(key, response.versionId(), HexFormat.of().formatHex(sha256));
    }

    /**
     * 정해진 시간(br.storage.presign-ttl) 동안만 열리는 주소를 만든다. S3를 부르지 않고 서명만 계산한다.
     * 주소를 가진 사람은 누구나 받을 수 있으므로, 당사자인지 확인한 뒤에 부른다.
     */
    public PresignedUrl presign(String key, String versionId) {
        // 비어 있으면 S3가 오류 없이 최신 버전을 열어 준다
        Assert.hasText(versionId, "versionId가 비어 있다");
        PresignedGetObjectRequest presigned = s3Presigner.presignGetObject(request -> request
                .signatureDuration(properties.presignTtl())
                .getObjectRequest(get -> get
                        .bucket(properties.bucket())
                        .key(key)
                        .versionId(versionId)));
        // S3는 초 단위로 만료시킨다. 소수점을 남기면 실제보다 최대 1초 늦은 시각을 알려 주게 된다
        return new PresignedUrl(presigned.url().toString(), presigned.expiration().truncatedTo(ChronoUnit.SECONDS));
    }

    /**
     * 체결되지 않은 약속의 원문과 서명 그림을 모두 지운다. 문서 행이 가리키지 않는 파일(저장하다 실패한 것 등)까지 지우려고 폴더째 지운다.
     * 중간에 실패하면 다시 부른다. 이미 지운 파일은 목록에 나오지 않는다.
     */
    public void deleteUnsigned(Long contractId) {
        deleteAll(properties.bucket(), "contracts/%d/original/".formatted(contractId));
        deleteAll(properties.signatureBucket(), "contracts/%d/".formatted(contractId));
    }

    /** 버전 ID를 주지 않으면 지웠다는 표시만 생기고 파일은 남는다. 그 표시도 함께 지운다 */
    private void deleteAll(String bucket, String prefix) {
        s3Client.listObjectVersionsPaginator(request -> request.bucket(bucket).prefix(prefix)).forEach(page -> {
            page.versions().forEach(version -> delete(bucket, version.key(), version.versionId()));
            page.deleteMarkers().forEach(marker -> delete(bucket, marker.key(), marker.versionId()));
        });
    }

    private void delete(String bucket, String key, String versionId) {
        s3Client.deleteObject(request -> request.bucket(bucket).key(key).versionId(versionId));
    }

    private static byte[] sha256(byte[] bytes) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(bytes);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("모든 Java에 있는 SHA-256을 찾지 못했다", e);
        }
    }
}
