package com.br.document.client;

import com.br.document.dto.PartyResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * contract-service 내부 API. 서비스 토큰과 오류 변환은 common의 FeignCommonConfig가, 시간 제한은 application.yaml이 맡는다.
 * 트랜잭션 안에서 부르지 않는다(공통 규칙 7장).
 */
@FeignClient(name = "contract", url = "${br.contract.base-url}")
public interface ContractClient {

    /** INT-CTR-02 당사자 확인. 당사자가 아니어도 200이다. 없는 계약이면 InternalApiException(CONTRACT_NOT_FOUND)이다 */
    @GetMapping("/internal/contracts/{contractId}/parties")
    PartyResponse getParty(@PathVariable("contractId") Long contractId, @RequestParam("userId") Long userId);
}
