package com.br.document.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.br.common.error.BusinessException;
import com.br.common.error.CommonErrorCode;
import com.br.document.SiloConfiguration;
import com.br.document.TestcontainersConfiguration;
import com.br.document.client.DocumentStorage;
import com.br.document.config.StorageProperties;
import com.br.document.dto.OriginalDocumentRequest;
import com.br.document.dto.OriginalDocumentRequest.Installment;
import com.br.document.dto.OriginalDocumentRequest.Kind;
import com.br.document.dto.OriginalDocumentRequest.Parties;
import com.br.document.dto.OriginalDocumentRequest.Party;
import com.br.document.dto.OriginalDocumentRequest.Terms;
import com.br.document.entity.ContractDocument;
import com.br.document.entity.DocumentContent;
import com.br.document.entity.DocumentKind;
import com.br.document.entity.DocumentStatus;
import com.br.document.entity.PartyRole;
import com.br.document.repository.ContractDocumentRepository;
import com.br.document.service.OriginalDocumentService.Result;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import software.amazon.awssdk.services.s3.S3Client;

/** 앱 전체를 MariaDB, Silo와 함께 띄운다. S3 저장은 실제로 하고, 호출 횟수를 세거나 겹치게 할 때만 끼어든다 */
@SpringBootTest
@Import({TestcontainersConfiguration.class, SiloConfiguration.class})
class OriginalDocumentServiceTest {

    private static final String DOC_NO = "L-20261119-0042";

    @Autowired
    private OriginalDocumentService service;

    @Autowired
    private ContractDocumentRepository repository;

    @Autowired
    private S3Client s3Client;

    @Autowired
    private StorageProperties properties;

    @Autowired
    private JdbcTemplate jdbc;

    @MockitoSpyBean
    private DocumentStorage storage;

    @AfterEach
    void 넣은_행을_지운다() {
        repository.deleteAll();
    }

    @Test
    void 처음이면_PDF를_S3에_넣고_그_파일의_지문을_돌려준다() throws Exception {
        Result result = service.create(request(42L, DOC_NO, 7L, 11L, 12L, 5_000L));

        assertThat(result.created()).isTrue();
        ContractDocument saved = repository.findAll().getFirst();
        assertThat(result.document().documentId()).isEqualTo(saved.getId());
        assertThat(result.document().contractNo()).isEqualTo(DOC_NO);
        assertThat(result.document().version()).isEqualTo(1);
        assertThat(saved.getStatus()).isEqualTo(DocumentStatus.READY);
        assertThat(saved.getKind()).isEqualTo(DocumentKind.ORIGINAL);
        assertThat(saved.getContractId()).isEqualTo(42L);
        assertThat(saved.getOfferId()).isEqualTo(7L);
        assertThat(saved.getLenderId()).isEqualTo(11L);
        assertThat(saved.getBorrowerId()).isEqualTo(12L);
        assertThat(saved.getS3Key()).isEqualTo("contracts/42/original/L-20261119-0042.pdf");

        byte[] pdf = s3Client.getObjectAsBytes(get -> get.bucket(properties.bucket())
                .key(saved.getS3Key()).versionId(saved.getS3VersionId())).asByteArray();
        assertThat(pdf).startsWith("%PDF".getBytes());
        assertThat(result.document().docHash()).isEqualTo(saved.getSha256())
                .isEqualTo(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(pdf)));
    }

    @Test
    void PDF에_찍은_조건과_글을_문서_행에도_저장한다() throws Exception {
        service.create(request(42L, DOC_NO, 7L, 11L, 12L, 5_000L));

        ContractDocument saved = repository.findAll().getFirst();
        DocumentContent content = saved.getContent();
        assertThat(content.version()).isEqualTo(1);
        assertThat(content.terms()).isEqualTo(new DocumentContent.Terms(10_000L, List.of(
                new DocumentContent.Installment("1", LocalDate.of(2026, 12, 31), 5_000L),
                new DocumentContent.Installment("2", LocalDate.of(2027, 1, 31), 5_000L))));
        assertThat(content.content().parties()).containsExactly(
                new DocumentContent.Party(PartyRole.LENDER, "박도윤", LocalDate.of(1998, 4, 12), "010-****-1111", true),
                new DocumentContent.Party(PartyRole.BORROWER, "이하린", LocalDate.of(2001, 9, 3), "010-****-2222", true));
        assertThat(content.content().contractDateLine()).isEqualTo("계약일 두 사람 서명이 모두 끝난 날");
        assertThat(content.content().articles()).extracting(DocumentContent.Article::no).containsExactly(1, 2, 3, 4, 5);

        assertThat(content.content().articles()).extracting(DocumentContent.Article::body).containsExactlyElementsOf(
                LoanNote.from(request(42L, DOC_NO, 7L, 11L, 12L, 5_000L)).articles().stream()
                        .map(article -> String.join("\n", article.clauses())).toList());

        // 사람이 읽은 글과 서명한 PDF가 다르면 안 된다
        String pdf = squeeze(pdfText(saved));
        assertThat(pdf).contains(squeeze(content.content().preamble()));
        assertThat(content.content().notes()).hasSize(3).allSatisfy(note -> assertThat(pdf).contains(squeeze(note)));
        assertThat(content.content().articles()).allSatisfy(article -> {
            assertThat(pdf).contains(squeeze("제%d조 (%s)".formatted(article.no(), article.title())));
            assertThat(article.body().split("\n")).allSatisfy(clause -> assertThat(pdf).contains(squeeze(clause)));
        });
    }

    @Test
    void DB에는_날짜를_글자로_넣고_전체_전화번호를_남기지_않는다() {
        service.create(request(42L, DOC_NO, 7L, 11L, 12L, 5_000L));

        String json = jdbc.queryForObject("select doc_cn from tb_ctrt_doc_m", String.class);
        assertThat(json).contains("\"2027-01-31\"", "\"1998-04-12\"", "\"LENDER\"")
                .doesNotContain("0000-1111", "0000-2222", "00001111", "00002222", "replacesContractNo");
    }

    @Test
    void 같은_제안으로_다시_오면_PDF를_만들지_않고_처음_지문을_돌려준다() {
        Result first = service.create(request(42L, DOC_NO, 7L, 11L, 12L, 5_000L));

        Result second = service.create(request(42L, DOC_NO, 7L, 11L, 12L, 5_000L));

        assertThat(second.created()).isFalse();
        assertThat(second.document()).isEqualTo(first.document());
        verify(storage, times(1)).put(any(), any(), any());
    }

    @Test
    void 두_요청이_겹쳐도_원문은_하나이고_둘_다_같은_지문을_받는다() {
        List<Result> results = createTogether(request(42L, DOC_NO, 7L, 11L, 12L, 5_000L));

        assertThat(results).extracting(Result::created).containsExactlyInAnyOrder(true, false);
        assertThat(results.get(0).document()).isEqualTo(results.get(1).document());
        assertThat(repository.findAll()).singleElement()
                .extracting(ContractDocument::getSha256).isEqualTo(results.getFirst().document().docHash());
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({
            "contractId, 43, L-20261119-0042, 11, 12",
            "contractNo, 42, L-20261119-0043, 11, 12",
            "lender,     42, L-20261119-0042, 13, 12",
            "borrower,   42, L-20261119-0042, 11, 13"
    })
    void 있던_원문과_요청이_다르면_지문을_주지_않는다(String field, long contractId, String docNo, long lender, long borrower) {
        service.create(request(42L, DOC_NO, 7L, 11L, 12L, 5_000L));

        assertThatThrownBy(() -> service.create(request(contractId, docNo, 7L, lender, borrower, 5_000L)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageEndingWith("다른 값=[" + field + "]");
    }

    @Test
    void 있던_원문과_버전이나_조건이_다르면_지문을_주지_않는다() {
        OriginalDocumentRequest first = request(42L, DOC_NO, 7L, 11L, 12L, 5_000L);
        service.create(first);
        Terms oneTime = new Terms(10_000L, List.of(new Installment("1", LocalDate.of(2026, 12, 31), 10_000L)));

        assertThatThrownBy(() -> service.create(new OriginalDocumentRequest(42L, DOC_NO, 2, Kind.ORIGINAL, 7L, null, null,
                first.parties(), oneTime)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageEndingWith("다른 값=[version, terms]");
    }

    @Test
    void 글을_저장하기_전에_만든_원문도_돌려준다() {
        Result first = service.create(request(42L, DOC_NO, 7L, 11L, 12L, 5_000L));
        jdbc.update("update tb_ctrt_doc_m set doc_cn = null");

        assertThat(service.create(request(42L, DOC_NO, 7L, 11L, 12L, 5_000L)).document()).isEqualTo(first.document());
    }

    @Test
    void 회차_합계가_원금과_다르면_아무것도_만들지_않고_거절한다() {
        assertThatThrownBy(() -> service.create(request(42L, DOC_NO, 7L, 11L, 12L, 4_999L)))
                .isInstanceOfSatisfying(BusinessException.class, e ->
                        assertThat(e.getErrorCode()).isEqualTo(CommonErrorCode.VALIDATION_FAILED));

        verify(storage, never()).put(any(), any(), any());
        assertThat(repository.count()).isZero();
    }

    @Test
    void 조건을_바꿔_다시_합의하면_같은_행을_새_제안의_원문으로_바꾼다() throws Exception {
        Result first = service.create(request(42L, DOC_NO, 7L, 11L, 12L, 5_000L));
        OriginalDocumentRequest changed = oneTimeRequest(8L);

        Result second = service.create(changed);

        assertThat(second.created()).isTrue();
        assertThat(second.document().documentId()).isEqualTo(first.document().documentId());
        assertThat(second.document().contractNo()).isEqualTo(DOC_NO);
        assertThat(second.document().docHash()).isNotEqualTo(first.document().docHash());

        ContractDocument saved = repository.findAll().getFirst();
        assertThat(repository.count()).isOne();
        assertThat(saved.getOfferId()).isEqualTo(8L);
        assertThat(saved.getSha256()).isEqualTo(second.document().docHash());
        assertThat(saved.getContent()).isEqualTo(LoanNote.from(changed).toContent(1));
        assertThat(saved.getUpdatedBy()).startsWith("SVC:");
        // 행이 가리키는 파일도 새 원문이다
        assertThat(squeeze(pdfText(saved))).contains("2027년1월31일").doesNotContain("2026년12월31일");

        // 새 제안으로 다시 부르면 바꾼 원문을 그대로 준다
        assertThat(service.create(changed)).isEqualTo(new Result(false, second.document()));
    }

    @Test
    void 늦게_도착한_옛_제안은_거절하고_새_원문은_그대로다() {
        Result newer = service.create(request(42L, DOC_NO, 8L, 11L, 12L, 5_000L));

        assertThatThrownBy(() -> service.create(request(42L, DOC_NO, 7L, 11L, 12L, 5_000L)))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThat(repository.findAll()).singleElement().satisfies(saved -> {
            assertThat(saved.getOfferId()).isEqualTo(8L);
            assertThat(saved.getSha256()).isEqualTo(newer.document().docHash());
        });
    }

    @Test
    void 바꾸는_요청이_겹쳐도_둘_다_같은_지문을_받는다() {
        service.create(request(42L, DOC_NO, 7L, 11L, 12L, 5_000L));
        List<Result> results = createTogether(request(42L, DOC_NO, 8L, 11L, 12L, 5_000L));

        assertThat(results).extracting(Result::created).containsExactlyInAnyOrder(true, false);
        assertThat(results.get(0).document()).isEqualTo(results.get(1).document());
        assertThat(repository.findAll()).singleElement()
                .extracting(ContractDocument::getSha256).isEqualTo(results.getFirst().document().docHash());
    }

    @Test
    void 체결된_서명본은_새_제안이_와도_바꾸지_않는다() {
        Result first = service.create(request(42L, DOC_NO, 7L, 11L, 12L, 5_000L));
        jdbc.update("update tb_ctrt_doc_m set doc_type_cd = 'SIGNED'");

        assertThatThrownBy(() -> service.create(request(42L, DOC_NO, 8L, 11L, 12L, 5_000L)))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThat(repository.findAll()).singleElement()
                .extracting(ContractDocument::getSha256).isEqualTo(first.document().docHash());
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({"약속, 43, 11, 12", "빌려준 사람, 42, 13, 12", "빌린 사람, 42, 11, 13", "뒤바뀐 두 사람, 42, 12, 11"})
    void 새_제안이라도_약속이나_당사자가_다르면_바꾸지_않고_오류를_낸다(String field, long contractId, long lender, long borrower) {
        Result first = service.create(request(42L, DOC_NO, 7L, 11L, 12L, 5_000L));

        assertThatThrownBy(() -> service.create(request(contractId, DOC_NO, 8L, lender, borrower, 5_000L)))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThat(repository.findAll()).singleElement()
                .extracting(ContractDocument::getSha256).isEqualTo(first.document().docHash());
    }

    @Test
    void 바뀐_차용증은_이전_원문을_두고_새_행으로_만들고_같은_변경이면_같은_지문을_준다() throws Exception {
        OriginalDocumentRequest first = request(42L, DOC_NO, 7L, 11L, 12L, 5_000L);
        Result original = service.create(first);
        OriginalDocumentRequest replacement = replacing(first, 31L, DOC_NO);

        Result created = service.create(replacement);
        Result again = service.create(replacement);

        assertThat(created.created()).isTrue();
        assertThat(again).isEqualTo(new Result(false, created.document()));
        assertThat(repository.findAll()).hasSize(2);
        assertThat(service.create(first).document()).isEqualTo(original.document());
        ContractDocument saved = repository.findById(created.document().documentId()).orElseThrow();
        assertThat(saved.getKind()).isEqualTo(DocumentKind.ORIGINAL);
        assertThat(saved.getOfferId()).isNull();
        assertThat(saved.getChangeId()).isEqualTo(31L);
        assertThat(squeeze(pdfText(saved)))
                .contains(squeeze("문서번호 " + DOC_NO + " 차용증을 대체한다"), squeeze("아직 갚지 않은 금"))
                .doesNotContain("24시간");
    }

    @Test
    void 수락이_취소된_뒤_새_변경을_수락하면_남은_원문을_새_변경의_것으로_바꾼다() {
        OriginalDocumentRequest first = request(42L, DOC_NO, 7L, 11L, 12L, 5_000L);
        service.create(first);
        Result cancelled = service.create(replacing(first, 31L, DOC_NO));
        // contract는 취소된 버전을 지우므로 다음 수락도 같은 문서번호로 온다
        OriginalDocumentRequest next = new OriginalDocumentRequest(42L, DOC_NO + "-2", 2, Kind.REPLACEMENT,
                null, 35L, DOC_NO, first.parties(), first.terms());

        Result created = service.create(next);

        assertThat(created.created()).isTrue();
        assertThat(created.document().documentId()).isEqualTo(cancelled.document().documentId());
        assertThat(created.document().docHash()).isNotEqualTo(cancelled.document().docHash());
        assertThat(service.create(next)).isEqualTo(new Result(false, created.document()));
        assertThat(repository.findAll()).extracting(ContractDocument::getChangeId)
                .containsExactlyInAnyOrder(null, 35L);
        // 늦게 도착한 옛 변경은 새 원문을 되돌리지 못한다
        assertThatThrownBy(() -> service.create(replacing(first, 31L, DOC_NO)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void 같은_변경인데_대체하는_문서번호가_다르면_거절한다() {
        OriginalDocumentRequest first = request(42L, DOC_NO, 7L, 11L, 12L, 5_000L);
        service.create(replacing(first, 31L, DOC_NO));

        assertThatThrownBy(() -> service.create(replacing(first, 31L, DOC_NO + "-9")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageEndingWith("다른 값=[replacesContractNo]");
    }

    @Test
    void S3에_넣지_못하면_행을_남기지_않아_다시_만들_수_있다() {
        OriginalDocumentRequest request = request(42L, DOC_NO, 7L, 11L, 12L, 5_000L);
        doThrow(new IllegalStateException("S3 실패")).doCallRealMethod().when(storage).put(any(), any(), any());

        assertThatThrownBy(() -> service.create(request)).hasMessage("S3 실패");
        assertThat(repository.count()).isZero();

        assertThat(service.create(request).created()).isTrue();
    }

    /** 둘 다 「없음」을 읽고 S3에 넣은 뒤에야 저장으로 넘어가게 해서 반드시 겹치게 한다 */
    private List<Result> createTogether(OriginalDocumentRequest request) {
        CyclicBarrier bothStored = new CyclicBarrier(2);
        doAnswer(call -> {
            Object file = call.callRealMethod();
            bothStored.await(20, TimeUnit.SECONDS);
            return file;
        }).when(storage).put(any(), any(), any());

        CompletableFuture<Result> a = CompletableFuture.supplyAsync(() -> service.create(request));
        CompletableFuture<Result> b = CompletableFuture.supplyAsync(() -> service.create(request));
        return List.of(a.join(), b.join());
    }

    private String pdfText(ContractDocument document) throws Exception {
        byte[] pdf = s3Client.getObjectAsBytes(get -> get.bucket(properties.bucket())
                .key(document.getS3Key()).versionId(document.getS3VersionId())).asByteArray();
        return String.join("", PdfTestSupport.pages(pdf));
    }

    /** PDF는 줄이 바뀌는 자리가 달라 빈칸을 빼고 비교한다 */
    private static String squeeze(String text) {
        return text.replaceAll("\\s+", "");
    }

    /** 원금 10,000원을 2027-01-31에 한 번에 갚는다 */
    private static OriginalDocumentRequest oneTimeRequest(long offerId) {
        return new OriginalDocumentRequest(42L, DOC_NO, 1, Kind.ORIGINAL, offerId, null, null,
                request(42L, DOC_NO, offerId, 11L, 12L, 5_000L).parties(),
                new Terms(10_000L, List.of(new Installment("1", LocalDate.of(2027, 1, 31), 10_000L))));
    }

    private static OriginalDocumentRequest replacing(OriginalDocumentRequest first, long changeId,
                                                     String replacesContractNo) {
        return new OriginalDocumentRequest(42L, DOC_NO + "-2", 2, Kind.REPLACEMENT,
                null, changeId, replacesContractNo, first.parties(), oneTimeRequest(7L).terms());
    }

    /** 원금은 10,000원이고 첫 회차는 5,000원이다 */
    private static OriginalDocumentRequest request(long contractId, String docNo, long offerId,
                                                   long lenderId, long borrowerId, long secondAmount) {
        return new OriginalDocumentRequest(contractId, docNo, 1, Kind.ORIGINAL, offerId, null, null,
                new Parties(
                        new Party(lenderId, "박도윤", LocalDate.of(1998, 4, 12), "010-0000-1111"),
                        new Party(borrowerId, "이하린", LocalDate.of(2001, 9, 3), "010-0000-2222")),
                new Terms(10_000L, List.of(
                        new Installment("1", LocalDate.of(2026, 12, 31), 5_000L),
                        new Installment("2", LocalDate.of(2027, 1, 31), secondAmount))));
    }
}
