package com.br.document.repository;

import com.br.document.entity.ContractDocument;
import com.br.document.entity.DocumentKind;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

public interface ContractDocumentRepository extends JpaRepository<ContractDocument, Long> {

    /** 이 제안으로 이미 만든 문서. DB가 (종류, 제안)을 유일하게 지켜서 많아야 하나다. offerId가 null이면 여러 개가 걸려 예외가 나므로 넣지 않는다 */
    Optional<ContractDocument> findByKindAndOfferId(DocumentKind kind, Long offerId);

    /** 이 계약에서 지문이 같은 문서. 문서번호가 PDF에 찍히고 유일해서 많아야 하나다 */
    Optional<ContractDocument> findByContractIdAndKindAndSha256(Long contractId, DocumentKind kind, String sha256);

    /**
     * 조건을 바꿔 다시 합의했을 때, 서명 전 원문을 새 제안의 것으로 바꾼다. 문서번호와 문서 ID는 그대로다.
     * 나중에 보낸 제안일수록 번호가 크다. 바꿀 원문이 없거나, 이미 같은 제안이나 더 새 제안의 원문이거나, 당사자가 다르면 0이다.
     *
     * @param next  새 제안의 원문. 저장하지 않은 객체다
     * @param actor 고친 사람(Auditor.current()). 이 쿼리는 BaseTimeEntity가 채워 주지 않는다
     */
    @Transactional
    @Modifying
    @Query("""
            update ContractDocument d
               set d.offerId = :#{#next.offerId}, d.s3Key = :#{#next.s3Key}, d.s3VersionId = :#{#next.s3VersionId},
                   d.sha256 = :#{#next.sha256}, d.content = :#{#next.content}, d.updatedBy = :actor
             where d.contractId = :#{#next.contractId} and d.docNo = :#{#next.docNo}
               and d.lenderId = :#{#next.lenderId} and d.borrowerId = :#{#next.borrowerId}
               and d.kind = ORIGINAL and d.offerId < :#{#next.offerId}""")
    int replaceOriginal(ContractDocument next, String actor);
}
