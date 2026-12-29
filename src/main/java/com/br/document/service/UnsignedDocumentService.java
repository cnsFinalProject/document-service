package com.br.document.service;

import com.br.common.event.ProcessedEvents;
import com.br.common.persistence.Auditor;
import com.br.document.repository.ContractDocumentRepository;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 체결되지 않고 끝난 약속의 원문을 30일 뒤에 지운다(F-CTR-14, 17, 21) */
@Slf4j
@Service
@RequiredArgsConstructor
public class UnsignedDocumentService {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    /** contract가 앱에 주는 offersPurgeAt과 같은 기간이다. 다르면 앱이 「지웠어요」라고 한 날과 어긋난다 */
    private static final Duration KEEP = Duration.ofDays(30);

    private final ContractDocumentRepository repository;
    private final ProcessedEvents processedEvents;

    /** 합의 전에 끝난 약속은 원문이 없어 적을 것이 없다 */
    @Transactional
    public void schedulePurge(ConsumerRecord<String, String> record, Long contractId, Instant endedAt) {
        if (!processedEvents.firstTime(record)) {
            return;
        }
        LocalDate purgeDate = LocalDate.ofInstant(endedAt.plus(KEEP), KST);
        int documents = repository.setPurgeDate(contractId, purgeDate, Auditor.current());
        log.info("협상 종료를 받음 contractId={} 원문={}건 purgeDate={}", contractId, documents, purgeDate);
    }
}
