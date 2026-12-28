package com.br.document.service;

import com.br.common.error.BusinessException;
import com.br.common.error.CommonErrorCode;
import com.br.document.client.ContractClient;
import com.br.document.client.DocumentStorage;
import com.br.document.dto.ContractDocumentResponse;
import com.br.document.dto.LoanNoteType;
import com.br.document.dto.PartyResponse;
import com.br.document.entity.ContractDocument;
import com.br.document.entity.DocumentKind;
import com.br.document.repository.ContractDocumentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 차용증 조회(API-DOC-01).
 * contract 응답을 기다리는 동안 DB 연결을 잡지 않도록 @Transactional을 붙이지 않는다.
 */
@Service
@RequiredArgsConstructor
public class DocumentQueryService {

    private static final String SIGNING = "SIGNING";

    private final ContractClient contractClient;
    private final ContractDocumentRepository repository;
    private final DocumentStorage storage;

    /** @param version 계약 버전. null이면 지금 버전 */
    public ContractDocumentResponse getLoanNote(Long contractId, Long userId, LoanNoteType type, Integer version) {
        PartyResponse party = contractClient.getParty(contractId, userId);
        if (!party.isParty()) {
            throw new BusinessException(CommonErrorCode.NOT_PARTY);
        }
        // 합의가 풀렸거나 끝난 조건의 원문은 보여 주지 않는다. 서명본(SIGNED)은 만드는 기능이 아직 없다(3.4.3.1)
        if (type != LoanNoteType.ORIGINAL || !SIGNING.equals(party.status())) {
            throw new BusinessException(DocumentErrorCode.DOCUMENT_NOT_FOUND);
        }

        ContractDocument original = repository
                .findFirstByContractIdAndKindOrderByIdDesc(contractId, DocumentKind.ORIGINAL)
                .orElseThrow(() -> new BusinessException(DocumentErrorCode.DOCUMENT_NOT_FOUND));
        if (original.getContent() == null) {
            throw new IllegalStateException("원문에 저장된 글이 없다 documentId=" + original.getId());
        }
        if (version != null && version != original.getContent().version()) {
            throw new BusinessException(DocumentErrorCode.DOCUMENT_NOT_FOUND);
        }
        return ContractDocumentResponse.original(original,
                storage.presign(original.getS3Key(), original.getS3VersionId()));
    }
}
