package com.br.document.service;

import com.br.common.error.BusinessException;
import com.br.common.error.CommonErrorCode;
import com.br.document.client.DocumentStorage;
import com.br.document.client.StoredFile;
import com.br.document.dto.OriginalDocumentRequest;
import com.br.document.dto.OriginalDocumentResponse;
import com.br.document.entity.ContractDocument;
import com.br.document.entity.DocumentKind;
import com.br.document.entity.DocumentStatus;
import com.br.document.repository.ContractDocumentRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

/**
 * 서명 전 차용증(원문)을 만든다(INT-DOC-01). 제안 하나에 원문은 하나다. PDF는 다시 만들면 지문이 달라지므로 처음 것을 계속 돌려준다.
 * PDF 만들기와 S3 저장이 DB 연결을 잡지 않도록 @Transactional을 붙이지 않는다. 트랜잭션 안에서 부르지도 않는다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OriginalDocumentService {

    private final ContractDocumentRepository repository;
    private final PdfRenderer pdfRenderer;
    private final DocumentStorage storage;

    /** @param created 이번에 만들었으면 true, 있던 원문이면 false */
    public record Result(boolean created, OriginalDocumentResponse document) {
    }

    public Result create(OriginalDocumentRequest request) {
        requireSameTotal(request.terms());

        Optional<ContractDocument> existing = find(request);
        if (existing.isPresent()) {
            return reuse(existing.get(), request);
        }

        LoanNote note = LoanNote.from(request);
        byte[] pdf = pdfRenderer.render("pdf/loan-note", Map.of("note", LoanNoteModel.from(note)));
        StoredFile file = storage.put(s3Key(request), pdf, "application/pdf");
        try {
            ContractDocument saved = repository.save(toDocument(request, file));
            log.info("원문을 만듦 documentId={} contractId={} offerId={}",
                    saved.getId(), saved.getContractId(), saved.getOfferId());
            return new Result(true, toResponse(saved, request));
        } catch (DataIntegrityViolationException e) {
            // 조회와 저장 사이에 같은 제안의 원문이 먼저 저장됐다. 그런 원문이 없으면 다른 문제이므로 그대로 던진다
            ContractDocument first = find(request).orElseThrow(() -> e);
            log.info("먼저 저장된 원문을 돌려줌 documentId={} offerId={}", first.getId(), first.getOfferId());
            return reuse(first, request);
        }
    }

    /** 틀린 금액이 찍힌 차용증에 서명하지 않게 막는 마지막 검사 */
    private static void requireSameTotal(OriginalDocumentRequest.Terms terms) {
        long total = terms.installments().stream()
                .map(OriginalDocumentRequest.Installment::amount)
                .reduce(0L, Math::addExact);
        if (total != terms.amount()) {
            throw new BusinessException(CommonErrorCode.VALIDATION_FAILED, "회차 금액의 합이 원금과 달라요.", Map.of());
        }
    }

    private Optional<ContractDocument> find(OriginalDocumentRequest request) {
        return repository.findByKindAndOfferId(DocumentKind.ORIGINAL, request.offerId());
    }

    /** 문서번호나 당사자가 다른 원문의 지문을 주면 그대로 서명된다. contract의 버그이므로 500으로 끝낸다 */
    private static Result reuse(ContractDocument document, OriginalDocumentRequest request) {
        List<String> different = new ArrayList<>();
        if (!document.getContractId().equals(request.contractId())) {
            different.add("contractId");
        }
        if (!document.getDocNo().equals(request.contractNo())) {
            different.add("contractNo");
        }
        if (!document.getLenderId().equals(request.parties().lender().userId())) {
            different.add("lender");
        }
        if (!document.getBorrowerId().equals(request.parties().borrower().userId())) {
            different.add("borrower");
        }
        if (!different.isEmpty()) {
            throw new IllegalStateException("있던 원문과 요청이 다르다 documentId=%d offerId=%d 다른 값=%s"
                    .formatted(document.getId(), document.getOfferId(), different));
        }
        return new Result(false, toResponse(document, request));
    }

    private static String s3Key(OriginalDocumentRequest request) {
        return "contracts/%d/original/%s.pdf".formatted(request.contractId(), request.contractNo());
    }

    private static ContractDocument toDocument(OriginalDocumentRequest request, StoredFile file) {
        return ContractDocument.builder()
                .docNo(request.contractNo())
                .contractId(request.contractId())
                .lenderId(request.parties().lender().userId())
                .borrowerId(request.parties().borrower().userId())
                .kind(DocumentKind.ORIGINAL)
                .offerId(request.offerId())
                .status(DocumentStatus.READY)
                .s3Key(file.key())
                .s3VersionId(file.versionId())
                .sha256(file.sha256())
                .build();
    }

    private static OriginalDocumentResponse toResponse(ContractDocument document, OriginalDocumentRequest request) {
        return new OriginalDocumentResponse(
                document.getId(), document.getDocNo(), request.version(), document.getSha256());
    }
}
