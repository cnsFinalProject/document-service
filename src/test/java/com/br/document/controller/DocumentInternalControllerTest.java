package com.br.document.controller;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.br.common.error.GlobalExceptionHandler;
import com.br.common.web.ServiceTokenInterceptor;
import com.br.document.dto.OriginalDocumentRequest;
import com.br.document.dto.OriginalDocumentRequest.Installment;
import com.br.document.dto.OriginalDocumentRequest.Kind;
import com.br.document.dto.OriginalDocumentRequest.Parties;
import com.br.document.dto.OriginalDocumentRequest.Party;
import com.br.document.dto.OriginalDocumentRequest.Terms;
import com.br.document.dto.OriginalDocumentResponse;
import com.br.document.dto.SignatureImageRequest;
import com.br.document.dto.SignatureImageResponse;
import com.br.document.service.OriginalDocumentService;
import com.br.document.service.OriginalDocumentService.Result;
import com.br.document.service.SignatureImageService;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class DocumentInternalControllerTest {

    private static final String TOKEN = "test-service-token";
    private static final String BODY = """
            {
              "contractId": 42,
              "contractNo": "L-20261119-0042",
              "version": 1,
              "kind": "ORIGINAL",
              "offerId": 7,
              "parties": {
                "lender":   { "userId": 11, "name": "박도윤", "birthDate": "1998-04-12", "phone": "010-0000-1111" },
                "borrower": { "userId": 12, "name": "이하린", "birthDate": "2001-09-03", "phone": "010-0000-2222" }
              },
              "terms": {
                "amount": 300000,
                "installments": [ { "label": "1", "dueDate": "2026-12-31", "amount": 300000 } ]
              }
            }
            """;
    /** BODY가 그대로 옮겨진 모양 */
    private static final OriginalDocumentRequest REQUEST = new OriginalDocumentRequest(
            42L, "L-20261119-0042", 1, Kind.ORIGINAL, 7L, null, null,
            new Parties(
                    new Party(11L, "박도윤", LocalDate.of(1998, 4, 12), "010-0000-1111"),
                    new Party(12L, "이하린", LocalDate.of(2001, 9, 3), "010-0000-2222")),
            new Terms(300_000L, List.of(new Installment("1", LocalDate.of(2026, 12, 31), 300_000L))));
    private static final OriginalDocumentResponse DOCUMENT =
            new OriginalDocumentResponse(5L, "L-20261119-0042", 1, "a".repeat(64));

    private final OriginalDocumentService service = mock(OriginalDocumentService.class);
    private final SignatureImageService signatureImageService = mock(SignatureImageService.class);
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new DocumentInternalController(service, signatureImageService))
            .addMappedInterceptors(new String[] {"/internal/**"}, new ServiceTokenInterceptor(TOKEN))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    @Test
    void 새로_만들면_201과_명세의_필드를_준다() throws Exception {
        when(service.create(REQUEST)).thenReturn(new Result(true, DOCUMENT));

        mockMvc.perform(create(BODY).header(ServiceTokenInterceptor.HEADER, TOKEN))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.documentId").value(5))
                .andExpect(jsonPath("$.contractNo").value("L-20261119-0042"))
                .andExpect(jsonPath("$.version").value(1))
                .andExpect(jsonPath("$.docHash").value("a".repeat(64)));
    }

    @Test
    void 바뀐_차용증_요청은_변경_번호와_이전_문서번호로_받는다() throws Exception {
        when(service.create(new OriginalDocumentRequest(42L, "L-20261119-0042-2", 2, Kind.REPLACEMENT, null, 31L,
                "L-20261119-0042", REQUEST.parties(), REQUEST.terms()))).thenReturn(new Result(true, DOCUMENT));
        // contract가 변경을 수락할 때 보내는 모양이다
        String body = BODY.replace("L-20261119-0042", "L-20261119-0042-2")
                .replace("\"version\": 1", "\"version\": 2")
                .replace("ORIGINAL", "REPLACEMENT")
                .replace("\"offerId\": 7", "\"changeId\": 31, \"replacesContractNo\": \"L-20261119-0042\"");

        mockMvc.perform(create(body).header(ServiceTokenInterceptor.HEADER, TOKEN))
                .andExpect(status().isCreated());
    }

    @Test
    void 있던_원문이면_200() throws Exception {
        when(service.create(REQUEST)).thenReturn(new Result(false, DOCUMENT));

        mockMvc.perform(create(BODY).header(ServiceTokenInterceptor.HEADER, TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.documentId").value(5));
    }

    @Test
    void 틀린_값이_있으면_400과_그_필드를_알려_주고_만들지_않는다() throws Exception {
        String wrong = BODY.replace("박도윤", "").replace("\"amount\": 300000,", "\"amount\": 0,");

        mockMvc.perform(create(wrong).header(ServiceTokenInterceptor.HEADER, TOKEN))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[*].field",
                        containsInAnyOrder("parties.lender.name", "terms.amount")));
        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @ValueSource(strings = {"REPLACEMENT", "SIGNED"})
    void 종류에_맞는_값이_없거나_모르는_종류면_400(String kind) throws Exception {
        mockMvc.perform(create(BODY.replace("ORIGINAL", kind)).header(ServiceTokenInterceptor.HEADER, TOKEN))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        verifyNoInteractions(service);
    }

    @Test
    void 있던_원문과_다르면_500이고_내부_내용은_주지_않는다() throws Exception {
        when(service.create(any())).thenThrow(new IllegalStateException("있던 원문과 요청이 다르다 documentId=5"));

        mockMvc.perform(create(BODY).header(ServiceTokenInterceptor.HEADER, TOKEN))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.message").value("일시적인 오류가 생겼어요. 잠시 뒤에 다시 시도해 주세요."));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "wrong-token"})
    void 서비스_토큰이_없거나_틀리면_401이고_만들지_않는다(String token) throws Exception {
        var request = create(BODY);
        if (!token.isEmpty()) {
            request.header(ServiceTokenInterceptor.HEADER, token);
        }

        mockMvc.perform(request)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        verifyNoInteractions(service);
    }

    @Test
    void 서명_그림을_저장하면_201과_넣은_자리를_준다() throws Exception {
        when(signatureImageService.save(new SignatureImageRequest(42L, 1, 12L, "aGVsbG8=")))
                .thenReturn(new SignatureImageResponse("contracts/42/v1/12.png", "v-1"));

        mockMvc.perform(saveSignature("""
                        { "contractId": 42, "version": 1, "userId": 12, "image": "aGVsbG8=" }"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.key").value("contracts/42/v1/12.png"))
                .andExpect(jsonPath("$.versionId").value("v-1"));
    }

    @Test
    void 서명_그림_요청에_빠진_값이_있으면_400이고_저장하지_않는다() throws Exception {
        mockMvc.perform(saveSignature("""
                        { "version": 0, "image": " " }"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[*].field",
                        containsInAnyOrder("contractId", "version", "userId", "image")));
        verifyNoInteractions(signatureImageService);
    }

    private static MockHttpServletRequestBuilder create(String body) {
        return post("/internal/documents").contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static MockHttpServletRequestBuilder saveSignature(String body) {
        return post("/internal/signature-images").contentType(MediaType.APPLICATION_JSON).content(body)
                .header(ServiceTokenInterceptor.HEADER, TOKEN);
    }
}
