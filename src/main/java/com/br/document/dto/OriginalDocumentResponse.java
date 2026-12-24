package com.br.document.dto;

/** @param docHash 원문 PDF의 SHA-256. 두 사람은 이 지문에 서명한다 */
public record OriginalDocumentResponse(Long documentId, String contractNo, Integer version, String docHash) {
}
