package com.br.document.dto;

/**
 * INT-CTR-02 응답 중 문서를 보여 줄지 정하는 데 쓰는 필드만 받는다.
 *
 * @param status contract의 계약 상태 이름. 당사자가 아니면 null. contract에 상태가 늘어도 읽기가 깨지지 않게 문자열로 받는다
 */
public record PartyResponse(
        boolean isParty,
        String status
) {
}
