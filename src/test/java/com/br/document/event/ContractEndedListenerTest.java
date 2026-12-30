package com.br.document.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.br.document.SiloConfiguration;
import com.br.document.TestcontainersConfiguration;
import com.br.document.entity.ContractDocument;
import com.br.document.entity.DocumentKind;
import com.br.document.entity.DocumentStatus;
import com.br.document.repository.ContractDocumentRepository;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;

/** 진짜 Kafka로 EVT-05를 보내 지울 날이 적히는 데까지 본다. */
@SpringBootTest(properties = "spring.kafka.listener.auto-startup=true")
@Import({TestcontainersConfiguration.class, SiloConfiguration.class})
@ExtendWith(OutputCaptureExtension.class)
@Testcontainers
class ContractEndedListenerTest {

    @Container
    @ServiceConnection
    static KafkaContainer kafka = new KafkaContainer("apache/kafka:3.9.1");

    @Autowired
    ContractDocumentRepository repository;
    @Autowired
    KafkaTemplate<String, String> kafkaTemplate;
    @Autowired
    ConsumerFactory<String, String> consumerFactory;
    @Autowired
    JdbcClient jdbcClient;

    private long offerId = 100;

    @AfterEach
    void 넣은_행을_지운다() {
        repository.deleteAll();
    }

    /** 앱은 끝난 시각 + 30일의 한국 날짜에 「지웠어요」로 바뀐다. 두 번째는 UTC로 12월 3일이고 한국은 12월 4일이다 */
    @ParameterizedTest
    @CsvSource({"2026-12-03T14:59:59.999Z, 2027-01-02", "2026-12-03T15:00:00Z, 2027-01-03"})
    void 이벤트를_받으면_원문에만_지울_날을_적는다(String endedAt, LocalDate purgeDate) {
        ContractDocument first = save(1L, DocumentKind.ORIGINAL);
        ContractDocument second = save(1L, DocumentKind.ORIGINAL);
        ContractDocument signed = save(1L, DocumentKind.SIGNED);
        ContractDocument other = save(2L, DocumentKind.ORIGINAL);
        // 컬럼 기본값이 이 서비스 이름이라, 수정자를 실제로 적는지 보려고 다른 값으로 바꿔 둔다
        jdbcClient.sql("UPDATE tb_ctrt_doc_m SET last_mdfr_id = 'MBR:1'").update();

        send(UUID.randomUUID().toString(), "{\"contractId\":1,\"endedAt\":\"" + endedAt + "\"}");

        await().untilAsserted(() -> assertThat(purgeDate(first)).isEqualTo(purgeDate));
        assertThat(purgeDate(second)).isEqualTo(purgeDate);
        assertThat(purgeDate(signed)).isNull();
        assertThat(purgeDate(other)).isNull();
        assertThat(repository.findById(first.getId()).orElseThrow().getUpdatedBy()).isEqualTo("SVC:document-service");
    }

    @Test
    void 같은_이벤트가_또_와도_한_번만_적고_원문이_없는_약속도_처리한다() {
        ContractDocument document = save(1L, DocumentKind.ORIGINAL);
        String eventId = UUID.randomUUID().toString();
        send(eventId, "{\"contractId\":1,\"endedAt\":\"2026-12-03T00:00:00Z\"}");
        await().untilAsserted(() -> assertThat(purgeDate(document)).isEqualTo(LocalDate.of(2027, 1, 2)));

        send(eventId, "{\"contractId\":1,\"endedAt\":\"2026-12-10T00:00:00Z\"}");
        String last = UUID.randomUUID().toString();
        send(last, "{\"contractId\":999,\"endedAt\":\"2026-12-03T00:00:00Z\"}");

        await().until(() -> processed(last) == 1);
        assertThat(purgeDate(document)).isEqualTo(LocalDate.of(2027, 1, 2));
    }

    @ParameterizedTest
    @ValueSource(strings = {"not json SECRET", "null", "{\"contractId\":1}", "{\"endedAt\":\"2026-12-03T00:00:00Z\"}"})
    void 읽을_수_없는_본문은_DLT로_보내고_로그에_본문을_남기지_않는다(String body, CapturedOutput output) {
        String eventId = UUID.randomUUID().toString();
        try (Consumer<String, String> consumer = consumerFactory.createConsumer("dlt-" + eventId, "")) {
            consumer.subscribe(List.of("contract-ended.DLT"));
            send(eventId, body);

            await().until(() -> has(consumer, body));
        }
        assertThat(processed(eventId)).isZero();
        assertThat(output.getAll()).doesNotContain("SECRET");
    }

    private static boolean has(Consumer<String, String> consumer, String body) {
        for (ConsumerRecord<String, String> record : consumer.poll(Duration.ofMillis(500))) {
            if (body.equals(record.value())) {
                return true;
            }
        }
        return false;
    }

    private void send(String eventId, String body) {
        ProducerRecord<String, String> record = new ProducerRecord<>(ContractEndedEvent.TOPIC, "1", body);
        record.headers().add("eventId", eventId.getBytes(StandardCharsets.UTF_8));
        kafkaTemplate.send(record).join();
    }

    private ContractDocument save(Long contractId, DocumentKind kind) {
        long id = offerId++;
        return repository.save(ContractDocument.builder().docNo("T-" + id).contractId(contractId).lenderId(11L).borrowerId(12L)
                .kind(kind).offerId(id).status(DocumentStatus.READY).s3Key("contracts/" + id).s3VersionId("v" + id)
                .sha256("a".repeat(64)).build());
    }

    private LocalDate purgeDate(ContractDocument document) {
        return repository.findById(document.getId()).orElseThrow().getPurgeDate();
    }

    private long processed(String eventId) {
        return jdbcClient.sql("SELECT COUNT(*) FROM tb_prcs_evt_l WHERE evt_id = ?").param(eventId).query(Long.class).single();
    }
}
