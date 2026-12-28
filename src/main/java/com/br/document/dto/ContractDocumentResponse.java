package com.br.document.dto;

import com.br.document.client.PresignedUrl;
import com.br.document.entity.ContractDocument;
import com.br.document.entity.DocumentContent;
import com.br.document.entity.DocumentStatus;
import java.time.Instant;

/**
 * API-DOC-01 응답. 이름과 생년월일이 들어 있어 로그에 찍지 않는다.
 *
 * @param docHash 원문 PDF의 SHA-256. 앱은 받은 PDF로 다시 계산해 서명에 싣는다
 * @param url     5분 동안 열리는 S3 주소
 * @param content 차용증에 적힌 글. 앱이 원문 화면을 그리는 데 쓴다
 */
public record ContractDocumentResponse(
        Long documentId,
        String contractNo,
        String docHash,
        String url,
        Instant urlExpiresAt,
        DocumentStatus status,
        boolean downloadable,
        DocumentContent.Terms terms,
        DocumentContent.Content content
) {

    /** 서명 전 원문은 보기만 한다 */
    public static ContractDocumentResponse original(ContractDocument document, PresignedUrl url) {
        return new ContractDocumentResponse(document.getId(), document.getDocNo(), document.getSha256(),
                url.url(), url.expiresAt(), document.getStatus(), false,
                document.getContent().terms(), document.getContent().content());
    }
}
