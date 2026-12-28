package com.br.document.dto;

/**
 * INT-CTR-02 응답 중 어떤 문서를 보여 줄지 정하는 데 쓰는 필드만 받는다.
 *
 * @param docHash 지금 서명을 기다리는 원문의 지문. 당사자가 아니거나 서명 단계가 아니면 null
 */
public record PartyResponse(
        boolean isParty,
        String docHash
) {
}
