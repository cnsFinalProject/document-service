package com.br.document.service;

import com.br.document.dto.OriginalDocumentRequest;
import com.br.document.entity.DocumentContent;
import com.br.document.entity.PartyRole;
import java.util.List;

/**
 * 차용증 한 장의 내용. 원문 PDF와 앱 서명 화면의 글이 모두 이 값에서 나온다. 조항 글은 여기에만 적는다.
 * 이름, 생년월일, 전화번호가 들어 있어 로그에 찍지 않는다.
 *
 * @param notes 조항 아래 안내. 번호는 양식에서 붙인다
 * @param contractDateNote 계약일 자리에 날짜 대신 적는 글
 */
record LoanNote(
        String contractNo,
        OriginalDocumentRequest.Parties parties,
        OriginalDocumentRequest.Terms terms,
        String preamble,
        List<Article> articles,
        List<String> notes,
        String contractDateNote,
        String replacesContractNo
) {

    /** @param clauses 조 안의 항. 번호까지 적은 글이다 */
    record Article(int no, String title, List<String> clauses) {
    }

    static LoanNote from(OriginalDocumentRequest request) {
        return new LoanNote(
                request.contractNo(),
                request.parties(),
                request.terms(),
                preamble(request),
                List.of(
                        new Article(1, "차용금과 지급", loanClauses(request)),
                        new Article(2, "변제 방법", List.of(
                                "1. 채무자는 아래 일정에 따라 바로바로 앱의 상환 기능으로 채권자 본인 명의의 주계좌에 갚는다.",
                                "2. 채무자는 각 회차의 금액을 한 번에 갚는다.",
                                "3. 회차의 금액이 채권자의 주계좌에 입금되면 그 회차는 변제된 것으로 하며, 바로바로는 회차마다 영수증을 발급한다.")),
                        new Article(3, "기한 전 변제와 일정 변경", List.of(
                                "1. 채무자는 상환일 전에 미리 갚을 수 없다.",
                                "2. 상환 일정은 바로바로 앱의 변경 요청(회차 나누기, 상환일 미루기)에 상대방이 동의한 경우에만 바꿀 수 있다. 변경은 이 계약에 대하여 3회까지 할 수 있으며, 수수료는 없다.",
                                "3. 상환 일정이 바뀌면 바뀐 일정으로 이 차용증을 대체하는 새 차용증을 작성하고, 채권자와 채무자가 다시 서명한다.")),
                        new Article(4, "전자문서와 전자서명", List.of(
                                "1. 이 계약은 전자문서로 작성한다.",
                                "2. 채권자와 채무자는 이 차용증에 한 전자서명을 서명 또는 기명날인에 갈음하는 것으로 합의한다.",
                                "3. 서명된 이 차용증은 변경할 수 없도록 보관되며, 채권자와 채무자는 바로바로 앱에서 언제든지 열람하고 내려받을 수 있다.")),
                        new Article(5, "체결 방식", List.of(
                                "채권자와 채무자는 바로바로 앱에서 위 조건에 합의하였고, 각자의 기기에서 이 차용증 전문을 확인한 뒤 휴대폰 본인인증을 거쳐 서명하였다. 두 사람의 서명이 모두 끝난 날을 계약일로 한다."))),
                List.of(
                        "상환일까지 갚지 않으면 지연손해금은 법이 정한 바에 따릅니다.",
                        "영수증, 완납 확인서, 거래 내역 증명서는 바로바로 앱에서 무료로 바로 발급받을 수 있습니다.",
                        "이 차용증은 공정증서가 아니므로, 이것만으로 강제집행을 할 수는 없습니다."),
                "두 사람 서명이 모두 끝난 날",
                request.replacesContractNo());
    }

    private static String preamble(OriginalDocumentRequest request) {
        String contract = "채권자와 채무자는 다음과 같이 금전소비대차계약을 체결한다.";
        // TODO(결정필요): 대체 문구의 확정된 글, 그리고 history의 필드가 정해지면 제6조(지금까지 거래)와 제7조(바뀐 내용)
        return request.kind() == OriginalDocumentRequest.Kind.REPLACEMENT
                ? "이 차용증은 문서번호 %s 차용증을 대체한다. %s".formatted(request.replacesContractNo(), contract)
                : contract;
    }

    /** 새 차용증의 금액은 아직 갚지 않은 돈이고 이미 보냈다. 첫 차용증의 글을 그대로 쓰면 한 번 더 빌려주는 글이 된다 */
    private static List<String> loanClauses(OriginalDocumentRequest request) {
        long amount = request.terms().amount();
        String korean = DocumentText.inKorean(amount);
        String number = DocumentText.withComma(amount);
        String noInterest = "2. 이 계약의 이자는 없다.";
        if (request.kind() == OriginalDocumentRequest.Kind.REPLACEMENT) {
            return List.of(
                    "1. 이 차용증의 금액은 대체되는 차용증에서 아직 갚지 않은 금 %s 원정(₩%s)이다."
                            .formatted(korean, number),
                    noInterest);
        }
        return List.of(
                "1. 채권자는 채무자에게 금 %s 원정(₩%s)을 빌려주고, 채무자는 이를 빌린다.".formatted(korean, number),
                noInterest,
                "3. 채권자는 계약일부터 24시간 안에 바로바로 앱의 송금 기능으로 위 금액을 채무자 본인 명의의 주계좌로 보낸다. 위 금액이 채무자의 주계좌에 입금된 날을 차용일로 한다.");
    }

    /** 문서 행에 저장할 조건과 글. 전화번호는 가린다 */
    DocumentContent toContent(int version) {
        return new DocumentContent(
                version,
                replacesContractNo,
                new DocumentContent.Terms(terms.amount(), terms.installments().stream()
                        .map(i -> new DocumentContent.Installment(i.label(), i.dueDate(), i.amount()))
                        .toList()),
                new DocumentContent.Content(
                        List.of(party(PartyRole.LENDER, parties.lender()), party(PartyRole.BORROWER, parties.borrower())),
                        preamble,
                        articles.stream()
                                .map(a -> new DocumentContent.Article(a.no(), a.title(), String.join("\n", a.clauses())))
                                .toList(),
                        notes,
                        "계약일 " + contractDateNote));
    }

    /** 본인인증을 마친 회원만 계약할 수 있어 양식에도 「휴대폰 본인인증 완료」로 찍는다 */
    private static DocumentContent.Party party(PartyRole role, OriginalDocumentRequest.Party party) {
        return new DocumentContent.Party(role, party.name(), party.birthDate(), maskPhone(party.phone()), true);
    }

    /** 01012345678이면 010-****-5678. 10, 11자리는 user의 가림 규칙과 같고, 다른 길이는 얼마나 드러날지 알 수 없어 모두 가린다 */
    static String maskPhone(String phone) {
        String digits = phone.replaceAll("[^0-9]", "");
        int length = digits.length();
        return length != 10 && length != 11 ? "***"
                : digits.substring(0, 3) + "-" + "*".repeat(length - 7) + "-" + digits.substring(length - 4);
    }
}
