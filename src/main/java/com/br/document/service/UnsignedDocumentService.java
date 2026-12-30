package com.br.document.service;

import com.br.common.client.InternalApiException;
import com.br.common.event.ProcessedEvents;
import com.br.common.persistence.Auditor;
import com.br.document.client.ContractClient;
import com.br.document.client.DocumentStorage;
import com.br.document.repository.ContractDocumentRepository;
import com.br.document.repository.ContractDocumentRepository.Target;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.function.Consumer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.scheduling.annotation.Scheduled;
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
    /** 이만큼 지나도 지울 날이 없으면 이벤트를 놓쳤는지 묻는다 */
    private static final Duration MISSED_AFTER = Duration.ofDays(1);

    private final ContractDocumentRepository repository;
    private final ProcessedEvents processedEvents;
    private final ContractClient contractClient;
    private final DocumentStorage storage;

    /** 합의 전에 끝난 약속은 원문이 없어 적을 것이 없다 */
    @Transactional
    public void schedulePurge(ConsumerRecord<String, String> record, Long contractId, Instant endedAt) {
        if (!processedEvents.firstTime(record)) {
            return;
        }
        LocalDate purgeDate = purgeDate(endedAt);
        int documents = repository.setPurgeDate(contractId, purgeDate, Auditor.current());
        log.info("협상 종료를 받음 contractId={} 원문={}건 purgeDate={}", contractId, documents, purgeDate);
    }

    /** contract와 S3를 부르는 동안 DB 연결을 잡지 않도록 @Transactional을 붙이지 않는다 */
    @Scheduled(cron = "${br.storage.purge-cron}", zone = "Asia/Seoul")
    @SchedulerLock(name = "unsigned-document-purge")
    public void purge() {
        Instant now = Instant.now();
        forEach(repository.findWithoutPurgeDate(now.minus(MISSED_AFTER)), target -> scheduleMissed(target, now));
        forEach(repository.findToPurge(LocalDate.ofInstant(now, KST)), this::purge);
    }

    /** 원문이 이벤트보다 늦게 저장됐거나 이벤트가 DLT로 간 약속. 끝난 시각을 알 수 없어 지금부터 센다 */
    private void scheduleMissed(Target target, Instant now) {
        if (isEnded(target)) {
            LocalDate purgeDate = purgeDate(now);
            repository.setPurgeDate(target.getContractId(), purgeDate, Auditor.current());
            log.warn("협상 종료 이벤트를 놓친 원문을 찾음 contractId={} purgeDate={}", target.getContractId(), purgeDate);
        }
    }

    /** 지운 파일은 되돌릴 수 없어 끝난 약속인지 한 번 더 본다. 행을 먼저 지우면 S3에서 실패했을 때 무엇을 지워야 하는지 알 수 없다 */
    private void purge(Target target) {
        Long contractId = target.getContractId();
        if (!isEnded(target)) {
            repository.setPurgeDate(contractId, null, Auditor.current());
            log.error("끝나지 않은 약속에 지울 날이 적혀 있어 지우지 않음 contractId={}", contractId);
            return;
        }
        storage.deleteUnsigned(contractId);
        repository.deleteOriginals(contractId);
        log.info("체결되지 않은 원문을 지움 contractId={}", contractId);
    }

    /** 끝난 약속은 30일 뒤 contract에서도 지워진다. 원문은 contract가 요청해야 생기므로, 없는 계약이면 끝나서 지워진 약속이다 */
    private boolean isEnded(Target target) {
        try {
            return contractClient.getParty(target.getContractId(), target.getLenderId()).isEnded();
        } catch (InternalApiException e) {
            if (e.is("CONTRACT_NOT_FOUND")) {
                return true;
            }
            throw e;
        }
    }

    /** 한 약속이 실패해도 나머지는 계속한다. 실패한 약속은 행이 그대로라 다음 차례에 다시 한다 */
    private static void forEach(List<Target> targets, Consumer<Target> work) {
        for (Target target : targets) {
            try {
                work.accept(target);
            } catch (RuntimeException e) {
                log.error("체결되지 않은 원문을 정리하다 실패 contractId={} {}",
                        target.getContractId(), e.getClass().getSimpleName());
            }
        }
    }

    private static LocalDate purgeDate(Instant endedAt) {
        return LocalDate.ofInstant(endedAt.plus(KEEP), KST);
    }
}
