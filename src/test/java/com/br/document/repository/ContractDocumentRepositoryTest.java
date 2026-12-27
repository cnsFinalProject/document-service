package com.br.document.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.br.document.TestcontainersConfiguration;
import com.br.document.entity.ContractDocument;
import com.br.document.entity.DocumentKind;
import com.br.document.entity.DocumentStatus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 서비스가 트랜잭션 없이 save를 부르므로 테스트도 트랜잭션으로 감싸지 않는다. 그래서 넣은 행을 직접 지운다. */
@DataJpaTest
@Import(TestcontainersConfiguration.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class ContractDocumentRepositoryTest {

    private static final long OFFER_ID = 7L;
    private static final String SHA256 = "a".repeat(64);

    @Autowired
    private ContractDocumentRepository repository;

    @AfterEach
    void 넣은_행을_지운다() {
        repository.deleteAll();
    }

    @Test
    void 저장한_원문을_제안으로_찾는다() {
        Long id = repository.save(original("L-20261119-0042", "version-1")).getId();

        ContractDocument found = repository.findByKindAndOfferId(DocumentKind.ORIGINAL, OFFER_ID).orElseThrow();

        assertThat(found).usingRecursiveComparison()
                .ignoringFields("id", "createdAt", "updatedAt", "createdBy", "updatedBy")
                .isEqualTo(original("L-20261119-0042", "version-1"));
        assertThat(found.getId()).isEqualTo(id);
        assertThat(found.getCreatedAt()).isNotNull();
        assertThat(found.getCreatedBy()).startsWith("SVC:");
    }

    @Test
    void 같은_제안의_원문을_또_넣으면_거절되고_처음_것만_남는다() {
        Long first = repository.save(original("L-20261119-0042", "version-1")).getId();

        // 제안 제약에 걸리는지 보려고 문서번호와 S3 버전은 다르게 준다
        assertThatThrownBy(() -> repository.save(original("L-20261119-0043", "version-2")))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uk_ctrt_doc_doc_type_cd_bss_prp_sn");

        assertThat(repository.findAll()).extracting(ContractDocument::getId).containsExactly(first);
    }

    private static ContractDocument original(String docNo, String s3VersionId) {
        return ContractDocument.builder()
                .docNo(docNo)
                .contractId(42L)
                .lenderId(11L)
                .borrowerId(12L)
                .kind(DocumentKind.ORIGINAL)
                .offerId(OFFER_ID)
                .status(DocumentStatus.READY)
                .s3Key("contracts/42/v1/original.pdf")
                .s3VersionId(s3VersionId)
                .sha256(SHA256)
                .build();
    }
}
