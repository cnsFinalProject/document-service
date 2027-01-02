package com.br.document.repository;

import com.br.document.entity.ContractDocument;
import com.br.document.entity.DocumentKind;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

public interface ContractDocumentRepository extends JpaRepository<ContractDocument, Long> {

    /** 이 제안으로 이미 만든 문서. DB가 (종류, 제안)을 유일하게 지켜서 많아야 하나다. offerId가 null이면 여러 개가 걸려 예외가 나므로 넣지 않는다 */
    Optional<ContractDocument> findByKindAndOfferId(DocumentKind kind, Long offerId);

    /** 이 변경 요청으로 만든 새 차용증의 원문 */
    Optional<ContractDocument> findByKindAndChangeId(DocumentKind kind, Long changeId);

    /** 이 계약에서 지문이 같은 문서. 문서번호가 PDF에 찍히고 유일해서 많아야 하나다 */
    Optional<ContractDocument> findByContractIdAndKindAndSha256(Long contractId, DocumentKind kind, String sha256);

    /**
     * 조건을 바꿔 다시 합의했거나 수락이 취소된 뒤 새 변경을 수락했을 때, 서명 전 원문을 새것으로 바꾼다.
     * 문서번호와 문서 ID는 그대로다. 나중에 보낸 제안과 변경일수록 번호가 크다.
     * 바꿀 원문이 없거나, 이미 같거나 더 새로운 제안이나 변경의 원문이거나, 당사자가 다르면 0이다.
     *
     * @param next  새 원문. 저장하지 않은 객체다
     * @param actor 고친 사람(Auditor.current()). 이 쿼리는 BaseTimeEntity가 채워 주지 않는다
     */
    @Transactional
    @Modifying
    @Query("""
            update ContractDocument d
               set d.offerId = :#{#next.offerId}, d.changeId = :#{#next.changeId},
                   d.s3Key = :#{#next.s3Key}, d.s3VersionId = :#{#next.s3VersionId},
                   d.sha256 = :#{#next.sha256}, d.content = :#{#next.content}, d.updatedBy = :actor
             where d.contractId = :#{#next.contractId} and d.docNo = :#{#next.docNo}
               and d.lenderId = :#{#next.lenderId} and d.borrowerId = :#{#next.borrowerId}
               and d.kind = ORIGINAL
               and (d.offerId < :#{#next.offerId} or d.changeId < :#{#next.changeId})""")
    int replaceOriginal(ContractDocument next, String actor);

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

    /** 지울 날이 없는 원문이 있는 약속. 이벤트를 놓쳤거나, 아직 서명 전이거나, 체결된 약속이다 */
    @Query("""
            select distinct d.contractId as contractId, d.lenderId as lenderId from ContractDocument d
             where d.kind = ORIGINAL and d.purgeDate is null and d.createdAt < :createdBefore""")
    List<Target> findWithoutPurgeDate(Instant createdBefore);

    /** 원문을 지울 날이 된 약속. 서명본, 영수증, 확인서는 날짜가 적혀 있어도 고르지 않는다 */
    @Query("""
            select distinct d.contractId as contractId, d.lenderId as lenderId from ContractDocument d
             where d.kind = ORIGINAL and d.purgeDate <= :today""")
    List<Target> findToPurge(LocalDate today);

    /** 이 약속의 원문 행을 모두 지운다 */
    @Transactional
    @Modifying
    @Query("delete from ContractDocument d where d.contractId = :contractId and d.kind = ORIGINAL")
    void deleteOriginals(Long contractId);

    /** contract에 상태를 물을 약속과 그 당사자 */
    interface Target {

        Long getContractId();

        Long getLenderId();
    }
}
