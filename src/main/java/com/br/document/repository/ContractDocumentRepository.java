package com.br.document.repository;

import com.br.document.entity.ContractDocument;
import com.br.document.entity.DocumentKind;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ContractDocumentRepository extends JpaRepository<ContractDocument, Long> {

    /** 이 제안으로 이미 만든 문서. DB가 (종류, 제안)을 유일하게 지켜서 많아야 하나다. offerId가 null이면 여러 개가 걸려 예외가 나므로 넣지 않는다 */
    Optional<ContractDocument> findByKindAndOfferId(DocumentKind kind, Long offerId);
}
