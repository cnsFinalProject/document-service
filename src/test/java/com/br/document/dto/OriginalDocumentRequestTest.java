package com.br.document.dto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import com.br.document.dto.OriginalDocumentRequest.Installment;
import com.br.document.dto.OriginalDocumentRequest.Kind;
import com.br.document.dto.OriginalDocumentRequest.Parties;
import com.br.document.dto.OriginalDocumentRequest.Party;
import com.br.document.dto.OriginalDocumentRequest.Terms;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class OriginalDocumentRequestTest {

    private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();
    private static final LocalDate DATE = LocalDate.of(2000, 1, 1);
    private static final Party LENDER = new Party(11L, "박도윤", DATE, "010-0000-1111");
    private static final Party BORROWER = new Party(12L, "이하린", DATE, "010-0000-2222");
    private static final Parties PARTIES = new Parties(LENDER, BORROWER);
    private static final Terms TERMS = new Terms(5_000L, List.of(new Installment("1", DATE, 5_000L)));

    @Test
    void 값이_모두_맞으면_통과한다() {
        // 문서번호는 DB 컬럼 길이인 40자까지 받는다
        assertThat(wrongFields(request("L".repeat(40), Kind.ORIGINAL, PARTIES, TERMS))).isEmpty();
    }

    @Test
    void 바뀐_차용증은_변경_번호와_이전_문서번호로_통과한다() {
        assertThat(wrongFields(replacement(null, 31L, "L-1"))).isEmpty();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("틀린_요청")
    void 틀린_값이_있으면_그_필드를_알려_준다(String field, OriginalDocumentRequest request) {
        assertThat(wrongFields(request)).containsExactly(field);
    }

    static Stream<Arguments> 틀린_요청() {
        return Stream.of(
                arguments("contractId", new OriginalDocumentRequest(null, "L-1", 1, Kind.ORIGINAL, 7L, null, null, PARTIES, TERMS)),
                arguments("version", new OriginalDocumentRequest(42L, "L-1", 0, Kind.ORIGINAL, 7L, null, null, PARTIES, TERMS)),
                arguments("basisOfKind", new OriginalDocumentRequest(42L, "L-1", 1, Kind.ORIGINAL, null, null, null, PARTIES, TERMS)),
                arguments("contractNo", request(" ", Kind.ORIGINAL, PARTIES, TERMS)),
                arguments("contractNo", request("L".repeat(41), Kind.ORIGINAL, PARTIES, TERMS)),
                arguments("kind", request("L-1", null, PARTIES, TERMS)),
                arguments("basisOfKind", request("L-1", Kind.REPLACEMENT, PARTIES, TERMS)),
                arguments("basisOfKind", replacement(7L, 31L, "L-1")),
                arguments("basisOfKind", replacement(null, null, "L-1")),
                arguments("basisOfKind", replacement(null, 31L, " ")),
                arguments("parties", request("L-1", Kind.ORIGINAL, null, TERMS)),
                arguments("parties.borrower", parties(LENDER, null)),
                arguments("parties.lender.userId", parties(new Party(null, "박도윤", DATE, "010-0000-1111"), BORROWER)),
                arguments("parties.lender.name", parties(new Party(11L, " ", DATE, "010-0000-1111"), BORROWER)),
                arguments("parties.lender.birthDate", parties(new Party(11L, "박도윤", null, "010-0000-1111"), BORROWER)),
                arguments("parties.borrower.phone", parties(LENDER, new Party(12L, "이하린", DATE, null))),
                arguments("terms", request("L-1", Kind.ORIGINAL, PARTIES, null)),
                arguments("terms.amount", terms(0L, new Installment("1", DATE, 5_000L))),
                arguments("terms.installments", terms(5_000L)),
                arguments("terms.installments[0].<list element>", terms(5_000L, (Installment) null)),
                arguments("terms.installments[0].label", terms(5_000L, new Installment("", DATE, 5_000L))),
                arguments("terms.installments[0].dueDate", terms(5_000L, new Installment("1", null, 5_000L))),
                arguments("terms.installments[0].amount", terms(5_000L, new Installment("1", DATE, -5_000L))));
    }

    private static OriginalDocumentRequest request(String contractNo, Kind kind, Parties parties, Terms terms) {
        return new OriginalDocumentRequest(42L, contractNo, 1, kind, 7L, null, null, parties, terms);
    }

    private static OriginalDocumentRequest replacement(Long offerId, Long changeId, String replacesContractNo) {
        return new OriginalDocumentRequest(
                42L, "L-1-2", 2, Kind.REPLACEMENT, offerId, changeId, replacesContractNo, PARTIES, TERMS);
    }

    private static OriginalDocumentRequest parties(Party lender, Party borrower) {
        return request("L-1", Kind.ORIGINAL, new Parties(lender, borrower), TERMS);
    }

    private static OriginalDocumentRequest terms(Long amount, Installment... installments) {
        return request("L-1", Kind.ORIGINAL, PARTIES, new Terms(amount, Arrays.asList(installments)));
    }

    private static List<String> wrongFields(OriginalDocumentRequest request) {
        return VALIDATOR.validate(request).stream().map(v -> v.getPropertyPath().toString()).toList();
    }
}
