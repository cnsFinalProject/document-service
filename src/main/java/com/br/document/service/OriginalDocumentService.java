package com.br.document.service;

import com.br.common.error.BusinessException;
import com.br.common.error.CommonErrorCode;
import com.br.common.persistence.Auditor;
import com.br.document.client.DocumentStorage;
import com.br.document.client.StoredFile;
import com.br.document.dto.OriginalDocumentRequest;
import com.br.document.dto.OriginalDocumentResponse;
import com.br.document.entity.ContractDocument;
import com.br.document.entity.DocumentContent;
import com.br.document.entity.DocumentKind;
import com.br.document.entity.DocumentStatus;
import com.br.document.repository.ContractDocumentRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

/**
 * 서명 전 차용증(원문)을 만든다(INT-DOC-01). 제안 하나에 원문은 하나다. PDF는 다시 만들면 지문이 달라지므로 처음 것을 계속 돌려준다.
 * 조건을 바꿔 다시 합의하면 문서번호가 같으므로, 앞 제안의 원문을 새 제안의 것으로 바꾼다.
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

        LoanNote note = LoanNote.from(request);
        DocumentContent content = note.toContent(request.version());
        Optional<ContractDocument> existing = find(request);
        if (existing.isPresent()) {
            return reuse(existing.get(), request, content);
        }

        byte[] pdf = pdfRenderer.render("pdf/loan-note", Map.of("note", LoanNoteModel.from(note)));
        StoredFile file = storage.put(s3Key(request), pdf, "application/pdf");
        ContractDocument next = toDocument(request, file, content);
        if (repository.replaceOriginal(next, Auditor.current()) == 1) {
            ContractDocument replaced = find(request).orElseThrow();
            log.info("원문을 새것으로 바꿈 documentId={} contractId={} offerId={} changeId={}",
                    replaced.getId(), replaced.getContractId(), replaced.getOfferId(),
                    replaced.getChangeId());
            return new Result(true, toResponse(replaced, request));
        }
        try {
            ContractDocument saved = repository.save(next);
            log.info("원문을 만듦 documentId={} contractId={} offerId={} changeId={}",
                    saved.getId(), saved.getContractId(), saved.getOfferId(), saved.getChangeId());
            return new Result(true, toResponse(saved, request));
        } catch (DataIntegrityViolationException e) {
            // 조회와 저장 사이에 같은 제안의 원문이 먼저 저장됐다. 그런 원문이 없으면 그대로 던진다.
            // 늦게 도착한 옛 제안이나 변경이 새 원문과 문서번호가 겹친 때도 여기서 거절된다
            ContractDocument first = find(request).orElseThrow(() -> e);
            log.info("먼저 저장된 원문을 돌려줌 documentId={} offerId={} changeId={}",
                    first.getId(), first.getOfferId(), first.getChangeId());
            return reuse(first, request, content);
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
        return switch (request.kind()) {
            case ORIGINAL -> repository.findByKindAndOfferId(DocumentKind.ORIGINAL, request.offerId());
            case REPLACEMENT -> repository.findByKindAndChangeId(DocumentKind.ORIGINAL, request.changeId());
        };
    }

    /** 문서번호, 당사자, 조건이 다른 원문의 지문을 주면 그대로 서명된다. contract의 버그이므로 500으로 끝낸다 */
    private static Result reuse(ContractDocument document, OriginalDocumentRequest request, DocumentContent content) {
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
        // 글은 비교하지 않는다. 조항 글을 고쳐 배포한 뒤에 같은 제안이 다시 오면 막히기 때문이다
        DocumentContent saved = document.getContent();
        if (saved != null && saved.version() != content.version()) {
            different.add("version");
        }
        if (saved != null && !Objects.equals(saved.replacesContractNo(), content.replacesContractNo())) {
            different.add("replacesContractNo");
        }
        if (saved != null && !saved.terms().equals(content.terms())) {
            different.add("terms");
        }
        if (!different.isEmpty()) {
            throw new IllegalStateException("있던 원문과 요청이 다르다 documentId=%d offerId=%d changeId=%d 다른 값=%s"
                    .formatted(document.getId(), document.getOfferId(), document.getChangeId(), different));
        }
        return new Result(false, toResponse(document, request));
    }

    private static String s3Key(OriginalDocumentRequest request) {
        return "contracts/%d/original/%s.pdf".formatted(request.contractId(), request.contractNo());
    }

    private static ContractDocument toDocument(OriginalDocumentRequest request, StoredFile file,
                                               DocumentContent content) {
        return ContractDocument.builder()
                .docNo(request.contractNo())
                .contractId(request.contractId())
                .lenderId(request.parties().lender().userId())
                .borrowerId(request.parties().borrower().userId())
                .kind(DocumentKind.ORIGINAL)
                .offerId(request.offerId())
                .changeId(request.changeId())
                .status(DocumentStatus.READY)
                .s3Key(file.key())
                .s3VersionId(file.versionId())
                .sha256(file.sha256())
                .content(content)
                .build();
    }

    private static OriginalDocumentResponse toResponse(ContractDocument document, OriginalDocumentRequest request) {
        return new OriginalDocumentResponse(
                document.getId(), document.getDocNo(), request.version(), document.getSha256());
    }
}
