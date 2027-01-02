package com.br.document.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.br.common.error.BusinessException;
import com.br.common.error.CommonErrorCode;
import com.br.common.error.ErrorCode;
import com.br.document.SiloConfiguration;
import com.br.document.TestcontainersConfiguration;
import com.br.document.client.ContractClient;
import com.br.document.client.DocumentStorage;
import com.br.document.dto.ContractDocumentResponse;
import com.br.document.dto.LoanNoteType;
import com.br.document.dto.OriginalDocumentRequest;
import com.br.document.dto.OriginalDocumentRequest.Installment;
import com.br.document.dto.OriginalDocumentRequest.Kind;
import com.br.document.dto.OriginalDocumentRequest.Parties;
import com.br.document.dto.OriginalDocumentRequest.Party;
import com.br.document.dto.OriginalDocumentRequest.Terms;
import com.br.document.dto.OriginalDocumentResponse;
import com.br.document.dto.PartyResponse;
import com.br.document.entity.DocumentContent;
import com.br.document.entity.DocumentStatus;
import com.br.document.repository.ContractDocumentRepository;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/** 원문은 실제로 만들어 MariaDB와 Silo에 넣고, contract의 답만 대신한다 */
@SpringBootTest
@Import({TestcontainersConfiguration.class, SiloConfiguration.class})
class DocumentQueryServiceTest {

    private static final long CONTRACT_ID = 42L;
    private static final long USER_ID = 11L;

    @Autowired
    private DocumentQueryService service;

    @Autowired
    private OriginalDocumentService originalDocumentService;

    @Autowired
    private ContractDocumentRepository repository;

    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private ContractClient contractClient;

    @MockitoSpyBean
    private DocumentStorage storage;

    @AfterEach
    void 넣은_행을_지운다() {
        repository.deleteAll();
    }

    @Test
    void 받은_주소로_연_PDF의_지문이_docHash와_같고_저장한_글을_준다() throws Exception {
        OriginalDocumentResponse created = create(CONTRACT_ID, "L-20261119-0042", 7L);
        contractAnswers(true, repository.findAll().getFirst().getSha256());

        ContractDocumentResponse response = get(LoanNoteType.ORIGINAL, null);

        HttpResponse<byte[]> pdf = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create(response.url())).build(), HttpResponse.BodyHandlers.ofByteArray());
        assertThat(pdf.statusCode()).isEqualTo(200);
        assertThat(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(pdf.body())))
                .isEqualTo(response.docHash())
                .isEqualTo(created.docHash());
        assertThat(response.urlExpiresAt()).isBetween(
                Instant.now().plus(Duration.ofMinutes(4)), Instant.now().plus(Duration.ofMinutes(5)));
        assertThat(response.documentId()).isEqualTo(created.documentId());
        assertThat(response.contractNo()).isEqualTo("L-20261119-0042");
        assertThat(response.status()).isEqualTo(DocumentStatus.READY);
        assertThat(response.downloadable()).isFalse();
        assertThat(response.terms()).isEqualTo(new DocumentContent.Terms(10_000L,
                List.of(new DocumentContent.Installment("1", LocalDate.of(2026, 12, 31), 10_000L))));
        assertThat(response.content().articles()).hasSize(5);
        assertThat(response.content().parties()).extracting(DocumentContent.Party::phoneMasked)
                .containsExactly("010-****-1111", "010-****-2222");
    }

    @Test
    void 당사자가_아니면_원문이_있어도_403이고_주소를_만들지_않는다() {
        create(CONTRACT_ID, "L-20261119-0042", 7L);
        contractAnswers(false, null);

        assertRejected(LoanNoteType.ORIGINAL, null, CommonErrorCode.NOT_PARTY);
    }

    @Test
    void contract가_지문을_주지_않으면_원문이_있어도_404() {
        create(CONTRACT_ID, "L-20261119-0042", 7L);
        contractAnswers(true, null);

        assertRejected(LoanNoteType.ORIGINAL, null, DocumentErrorCode.DOCUMENT_NOT_FOUND);
    }

    @Test
    void 서명본을_달라고_하면_원문을_대신_주지_않고_404() {
        create(CONTRACT_ID, "L-20261119-0042", 7L);
        contractAnswers(true, repository.findAll().getFirst().getSha256());

        assertRejected(LoanNoteType.SIGNED, null, DocumentErrorCode.DOCUMENT_NOT_FOUND);
    }

    @Test
    void 버전이_같을_때만_준다() {
        create(CONTRACT_ID, "L-20261119-0042", 7L);
        contractAnswers(true, repository.findAll().getFirst().getSha256());

        assertThat(get(LoanNoteType.ORIGINAL, 1).contractNo()).isEqualTo("L-20261119-0042");
        assertRejected(LoanNoteType.ORIGINAL, 2, DocumentErrorCode.DOCUMENT_NOT_FOUND);
    }

    @Test
    void 이_계약의_원문이_없으면_다른_계약의_것을_주지_않고_404() {
        contractAnswers(true, create(43L, "L-20261119-0043", 8L).docHash());

        assertRejected(LoanNoteType.ORIGINAL, null, DocumentErrorCode.DOCUMENT_NOT_FOUND);
    }

    @Test
    void 원문이_여러_개면_저장한_순서와_관계없이_contract가_정한_것을_준다() {
        OriginalDocumentResponse first = create(CONTRACT_ID, "L-20261119-0042", 7L);
        OriginalDocumentResponse second = create(CONTRACT_ID, "L-20261119-0042-2", 9L);

        contractAnswers(true, first.docHash());
        assertThat(get(LoanNoteType.ORIGINAL, null).docHash()).isEqualTo(first.docHash());
        contractAnswers(true, second.docHash());
        assertThat(get(LoanNoteType.ORIGINAL, null).docHash()).isEqualTo(second.docHash());
    }

    @Test
    void 글이_없는_옛_원문은_주소를_만들지_않고_실패한다() {
        create(CONTRACT_ID, "L-20261119-0042", 7L);
        jdbc.update("update tb_ctrt_doc_m set doc_cn = null");
        contractAnswers(true, repository.findAll().getFirst().getSha256());

        assertThatThrownBy(() -> get(LoanNoteType.ORIGINAL, null)).isInstanceOf(IllegalStateException.class);
        verify(storage, never()).presign(any(), any());
    }

    @Test
    void contract가_빈_답을_주면_원문을_열지_않는다() {
        create(CONTRACT_ID, "L-20261119-0042", 7L);
        when(contractClient.getParty(CONTRACT_ID, USER_ID)).thenReturn(null);

        assertThatThrownBy(() -> get(LoanNoteType.ORIGINAL, null)).isInstanceOf(NullPointerException.class);
        verify(storage, never()).presign(any(), any());
    }

    private void contractAnswers(boolean isParty, String docHash) {
        when(contractClient.getParty(CONTRACT_ID, USER_ID)).thenReturn(new PartyResponse(isParty, null, docHash));
    }

    private ContractDocumentResponse get(LoanNoteType type, Integer version) {
        return service.getLoanNote(CONTRACT_ID, USER_ID, type, version);
    }

    private void assertRejected(LoanNoteType type, Integer version, ErrorCode code) {
        clearInvocations(storage);
        assertThatThrownBy(() -> get(type, version)).isInstanceOfSatisfying(BusinessException.class,
                e -> assertThat(e.getErrorCode()).isEqualTo(code));
        verify(storage, never()).presign(any(), any());
    }

    private OriginalDocumentResponse create(long contractId, String docNo, long offerId) {
        return originalDocumentService.create(new OriginalDocumentRequest(contractId, docNo, 1,
                Kind.ORIGINAL, offerId, null, null,
                new Parties(
                        new Party(USER_ID, "박도윤", LocalDate.of(1998, 4, 12), "010-0000-1111"),
                        new Party(12L, "이하린", LocalDate.of(2001, 9, 3), "010-0000-2222")),
                new Terms(10_000L, List.of(new Installment("1", LocalDate.of(2026, 12, 31), 10_000L))))).document();
    }
}
