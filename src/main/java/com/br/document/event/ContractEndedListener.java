package com.br.document.event;

import com.br.document.service.UnsignedDocumentService;
import lombok.RequiredArgsConstructor;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/** EVT-05를 받아 원문을 지울 날을 적는다 */
@Component
@RequiredArgsConstructor
public class ContractEndedListener {

    private final UnsignedDocumentService unsignedDocumentService;
    private final JsonMapper jsonMapper;

    @KafkaListener(topics = ContractEndedEvent.TOPIC)
    public void on(ConsumerRecord<String, String> record) {
        ContractEndedEvent event = read(record.value());
        unsignedDocumentService.schedulePurge(record, event.contractId(), event.endedAt());
    }

    /** 다시 해도 같은 본문이라 IllegalArgumentException으로 바로 DLT에 보낸다. Jackson 예외에는 본문이 들어 있어 원인으로 붙이지 않는다 */
    private ContractEndedEvent read(String body) {
        ContractEndedEvent event = null;
        if (body != null) {
            try {
                event = jsonMapper.readValue(body, ContractEndedEvent.class);
            } catch (JacksonException e) {
                throw new IllegalArgumentException("contract-ended 본문을 읽을 수 없습니다.");
            }
        }
        if (event == null || event.contractId() == null || event.endedAt() == null) {
            throw new IllegalArgumentException("contract-ended 필수 칸이 비었습니다.");
        }
        return event;
    }
}
