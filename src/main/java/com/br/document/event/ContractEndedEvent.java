package com.br.document.event;

import java.time.Instant;

/** EVT-05 협상 종료(contract → document) */
public record ContractEndedEvent(Long contractId, Instant endedAt) {

    public static final String TOPIC = "contract-ended";
}
