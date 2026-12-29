package com.br.document.repository;

import com.br.document.entity.ContractDocument;
import com.br.document.entity.DocumentKind;
import java.time.LocalDate;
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
     * 이 약속의 원문을 지울 날을 적는다. null이면 비운다. 원문이 없으면 0이다.
     * 엔티티로 고치면 모든 컬럼을 다시 써서 그 사이 바뀐 값을 덮을 수 있어 이 컬럼만 고친다.
     *
     * @param actor 고친 사람(Auditor.current()). 이 쿼리는 BaseTimeEntity가 채워 주지 않는다
     */
    @Transactional
    @Modifying
    @Query("""
            update ContractDocument d set d.purgeDate = :purgeDate, d.updatedBy = :actor
             where d.contractId = :contractId and d.kind = ORIGINAL""")
    int setPurgeDate(Long contractId, LocalDate purgeDate, String actor);
}
