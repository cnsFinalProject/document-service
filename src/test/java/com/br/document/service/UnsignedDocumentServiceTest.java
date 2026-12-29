package com.br.document.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.br.common.client.InternalApiException;
import com.br.common.client.RemoteErrorCode;
import com.br.document.SiloConfiguration;
import com.br.document.TestcontainersConfiguration;
import com.br.document.client.ContractClient;
import com.br.document.client.DocumentStorage;
import com.br.document.client.StoredFile;
import com.br.document.dto.PartyResponse;
import com.br.document.entity.ContractDocument;
import com.br.document.entity.DocumentKind;
import com.br.document.entity.DocumentStatus;
import com.br.document.repository.ContractDocumentRepository;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.services.s3.S3Client;

/** 진짜 DB와 Silo에서 예약 작업 한 바퀴를 직접 부른다. contract만 가짜다. */
@SpringBootTest
@Import({TestcontainersConfiguration.class, SiloConfiguration.class})
@ExtendWith(OutputCaptureExtension.class)
class UnsignedDocumentServiceTest {

    private static final long LENDER_ID = 11L;
    private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Seoul"));

    @Autowired
    UnsignedDocumentService service;
    @Autowired
    ContractDocumentRepository repository;
    @Autowired
    JdbcClient jdbcClient;
    @Autowired
    S3Client s3Client;
    @MockitoSpyBean
    DocumentStorage storage;
    @MockitoBean
    ContractClient contractClient;

    /** 지우지 않은 파일이 다음 테스트의 키와 겹치지 않게 테스트끼리 이어서 센다 */
    private static long offerId = 100;

    @BeforeEach
    void 모든_약속이_끝났다() {
        when(contractClient.getParty(any(), eq(LENDER_ID))).thenReturn(party("ENDED"));
    }

    @AfterEach
    void 넣은_행을_지운다() {
        repository.deleteAll();
    }

    @Test
    void 지울_날이_된_원문만_파일과_행을_지운다() {
        ContractDocument past = save(11L, DocumentKind.ORIGINAL, TODAY.minusDays(3));
        ContractDocument today = save(12L, DocumentKind.ORIGINAL, TODAY);
        ContractDocument tomorrow = save(13L, DocumentKind.ORIGINAL, TODAY.plusDays(1));
        ContractDocument signed = save(14L, DocumentKind.SIGNED, null);
        jdbcClient.sql("UPDATE tb_ctrt_doc_m SET kpng_end_ymd = ? WHERE sn = ?").params(TODAY.minusDays(3), signed.getId()).update();
        ContractDocument signedOfPast = save(11L, DocumentKind.SIGNED, TODAY.minusDays(3));

        service.purge();

        assertThat(repository.findAll()).extracting(ContractDocument::getId)
                .containsExactlyInAnyOrder(tomorrow.getId(), signed.getId(), signedOfPast.getId());
        assertThat(versions(past)).isZero();
        assertThat(versions(today)).isZero();
        assertThat(versions(tomorrow)).isOne();
        assertThat(versions(signed)).isOne();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"SIGNING", "REPAYING"})
    void 끝나지_않은_약속이면_지울_날이_됐어도_지우지_않고_날짜를_비운다(String status, CapturedOutput output) {
        ContractDocument document = save(21L, DocumentKind.ORIGINAL, TODAY);
        when(contractClient.getParty(21L, LENDER_ID)).thenReturn(party(status));

        service.purge();

        assertThat(purgeDate(document)).isNull();
        assertThat(versions(document)).isOne();
        verify(storage, never()).deleteUnsigned(21L);
        assertThat(output.getAll()).contains("끝나지 않은 약속에 지울 날이 적혀 있어 지우지 않음 contractId=21");
    }

    @Test
    void 하루가_지나도_지울_날이_없는_원문은_끝난_약속일_때만_30일_뒤로_적는다() {
        ContractDocument missed = createdHoursAgo(save(31L, DocumentKind.ORIGINAL, null), 25);
        ContractDocument signing = createdHoursAgo(save(32L, DocumentKind.ORIGINAL, null), 25);
        ContractDocument fresh = createdHoursAgo(save(33L, DocumentKind.ORIGINAL, null), 23);
        createdHoursAgo(save(34L, DocumentKind.SIGNED, null), 25);
        when(contractClient.getParty(32L, LENDER_ID)).thenReturn(party("SIGNING"));

        service.purge();

        assertThat(purgeDate(missed)).isEqualTo(TODAY.plusDays(30));
        assertThat(purgeDate(signing)).isNull();
        assertThat(purgeDate(fresh)).isNull();
        verify(contractClient, never()).getParty(33L, LENDER_ID);
        verify(contractClient, never()).getParty(34L, LENDER_ID);
        assertThat(versions(missed)).isOne();
    }

    @Test
    void contract에서_이미_지워진_약속은_끝난_것으로_보고_다른_오류면_지우지_않는다() {
        ContractDocument gone = save(51L, DocumentKind.ORIGINAL, TODAY);
        ContractDocument goneAndMissed = createdHoursAgo(save(52L, DocumentKind.ORIGINAL, null), 25);
        ContractDocument refused = save(53L, DocumentKind.ORIGINAL, TODAY);
        when(contractClient.getParty(51L, LENDER_ID)).thenThrow(remoteError("CONTRACT_NOT_FOUND"));
        when(contractClient.getParty(52L, LENDER_ID)).thenThrow(remoteError("CONTRACT_NOT_FOUND"));
        when(contractClient.getParty(53L, LENDER_ID)).thenThrow(remoteError("NOT_FOUND"));

        service.purge();

        assertThat(repository.findAll()).extracting(ContractDocument::getId)
                .containsExactlyInAnyOrder(goneAndMissed.getId(), refused.getId());
        assertThat(versions(gone)).isZero();
        assertThat(purgeDate(goneAndMissed)).isEqualTo(TODAY.plusDays(30));
        assertThat(versions(goneAndMissed)).isOne();
        assertThat(purgeDate(refused)).isEqualTo(TODAY);
        assertThat(versions(refused)).isOne();
    }

    @Test
    void 실패한_약속은_그대로_두고_다음_차례에_지우며_나머지는_계속_지운다(CapturedOutput output) {
        ContractDocument s3Down = save(41L, DocumentKind.ORIGINAL, TODAY);
        ContractDocument contractDown = save(42L, DocumentKind.ORIGINAL, TODAY);
        ContractDocument fine = save(43L, DocumentKind.ORIGINAL, TODAY);
        doThrow(SdkClientException.create("SECRET")).when(storage).deleteUnsigned(41L);
        when(contractClient.getParty(42L, LENDER_ID)).thenThrow(new IllegalStateException("SECRET"));

        service.purge();

        assertThat(repository.findAll()).extracting(ContractDocument::getId)
                .containsExactlyInAnyOrder(s3Down.getId(), contractDown.getId());
        assertThat(purgeDate(contractDown)).isEqualTo(TODAY);
        assertThat(versions(contractDown)).isOne();
        assertThat(versions(fine)).isZero();
        assertThat(output.getAll()).contains("contractId=41 SdkClientException", "contractId=42 IllegalStateException")
                .doesNotContain("SECRET");

        doCallRealMethod().when(storage).deleteUnsigned(41L);
        service.purge();

        assertThat(repository.findAll()).extracting(ContractDocument::getId).containsExactly(contractDown.getId());
        assertThat(versions(s3Down)).isZero();
    }

    private static InternalApiException remoteError(String code) {
        return new InternalApiException(new RemoteErrorCode(code, HttpStatus.NOT_FOUND, "없음"), Map.of());
    }

    private static PartyResponse party(String status) {
        return new PartyResponse(status != null, status, null);
    }

    private ContractDocument save(Long contractId, DocumentKind kind, LocalDate purgeDate) {
        long id = offerId++;
        String key = "contracts/%d/original/T-%d.pdf".formatted(contractId, id);
        StoredFile file = storage.put(key, ("pdf" + id).getBytes(StandardCharsets.UTF_8), "application/pdf");
        ContractDocument saved = repository.save(ContractDocument.builder().docNo("T-" + id).contractId(contractId)
                .lenderId(LENDER_ID).borrowerId(12L).kind(kind).offerId(id).status(DocumentStatus.READY)
                .s3Key(key).s3VersionId(file.versionId()).sha256(file.sha256()).build());
        repository.setPurgeDate(contractId, purgeDate, "SVC:document-service");
        return saved;
    }

    private ContractDocument createdHoursAgo(ContractDocument document, int hours) {
        jdbcClient.sql("UPDATE tb_ctrt_doc_m SET crt_dt = UTC_TIMESTAMP(3) - INTERVAL ? HOUR WHERE sn = ?")
                .params(hours, document.getId()).update();
        return document;
    }

    private LocalDate purgeDate(ContractDocument document) {
        return repository.findById(document.getId()).orElseThrow().getPurgeDate();
    }

    private int versions(ContractDocument document) {
        return s3Client.listObjectVersions(request -> request.bucket("contracts").prefix(document.getS3Key())).versions().size();
    }
}
