package com.br.document.dto;

/**
 * INT-CTR-02 응답 중 어떤 문서를 보여 주고 지울지 정하는 데 쓰는 필드만 받는다.
 *
 * @param status 계약 상태. 당사자가 아니면 null. contract에 새 상태가 생겨도 읽히게 문자열로 받는다
 * @param docHash 지금 서명을 기다리는 원문의 지문. 당사자가 아니거나 서명 단계가 아니면 null
 */
public record PartyResponse(
        boolean isParty,
        String status,
        String docHash
) {

    /** 체결되지 않고 끝난 약속인가. 끝난 약속은 다시 살아나지 않는다 */
    public boolean isEnded() {
        return "ENDED".equals(status);
    }
}
