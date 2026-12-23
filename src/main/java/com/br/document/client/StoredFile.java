package com.br.document.client;

/**
 * S3에 넣은 파일의 위치와 지문. 문서 테이블의 s3_key, s3_ver_id, sha256_hash에 그대로 적는다.
 *
 * @param sha256 파일의 SHA-256. 소문자 16진수 64자
 */
public record StoredFile(
        String key,
        String versionId,
        String sha256
) {
}
