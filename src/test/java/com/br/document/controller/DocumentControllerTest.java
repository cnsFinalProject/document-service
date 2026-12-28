package com.br.document.controller;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.br.common.auth.CurrentUserArgumentResolver;
import com.br.common.error.GlobalExceptionHandler;
import com.br.common.web.GatewayHeaders;
import com.br.document.dto.ContractDocumentResponse;
import com.br.document.dto.LoanNoteType;
import com.br.document.entity.DocumentContent;
import com.br.document.entity.DocumentStatus;
import com.br.document.entity.PartyRole;
import com.br.document.service.DocumentQueryService;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class DocumentControllerTest {

    private static final String URL = "/api/v1/contracts/42/document";

    private final DocumentQueryService service = mock(DocumentQueryService.class);
    private final MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new DocumentController(service))
            .setCustomArgumentResolvers(new CurrentUserArgumentResolver())
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    @Test
    void 앱이_읽는_모양으로_준다() throws Exception {
        when(service.getLoanNote(42L, 11L, LoanNoteType.ORIGINAL, null)).thenReturn(new ContractDocumentResponse(
                5L, "L-20261119-0042", "a".repeat(64), "https://s3/file", Instant.parse("2026-12-28T05:35:00Z"),
                DocumentStatus.READY, false,
                new DocumentContent.Terms(300_000L,
                        List.of(new DocumentContent.Installment("1", LocalDate.of(2027, 1, 31), 300_000L))),
                new DocumentContent.Content(
                        List.of(new DocumentContent.Party(PartyRole.LENDER, "박도윤", LocalDate.of(1998, 4, 12),
                                "010-****-1111", true)),
                        "머리말", List.of(new DocumentContent.Article(1, "차용금", "1. 첫 항\n2. 둘째 항")),
                        List.of("안내"), "계약일 안내")));

        mockMvc.perform(get(URL).param("type", "ORIGINAL").header(GatewayHeaders.USER_ID, "11")
                        .header(GatewayHeaders.USER_ROLE, "USER"))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {
                          "documentId": 5, "contractNo": "L-20261119-0042", "docHash": "%s",
                          "url": "https://s3/file", "urlExpiresAt": "2026-12-28T05:35:00Z",
                          "status": "READY", "downloadable": false,
                          "terms": { "amount": 300000,
                            "installments": [{ "label": "1", "dueDate": "2027-01-31", "amount": 300000 }] },
                          "content": {
                            "parties": [{ "role": "LENDER", "name": "박도윤", "birthDate": "1998-04-12",
                              "phoneMasked": "010-****-1111", "identityVerified": true }],
                            "preamble": "머리말",
                            "articles": [{ "no": 1, "title": "차용금", "body": "1. 첫 항\\n2. 둘째 항" }],
                            "notes": ["안내"], "contractDateLine": "계약일 안내" }
                        }
                        """.formatted("a".repeat(64)), JsonCompareMode.STRICT));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "?type=RECEIPT", "?type=original", "?type=ORIGINAL&version=x"})
    void 종류가_없거나_틀리면_400이고_조회하지_않는다(String query) throws Exception {
        mockMvc.perform(get(URL + query).header(GatewayHeaders.USER_ID, "11").header(GatewayHeaders.USER_ROLE, "USER"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        verifyNoInteractions(service);
    }

    @Test
    void 로그인한_사람이_없으면_401() throws Exception {
        mockMvc.perform(get(URL).param("type", "ORIGINAL"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        verifyNoInteractions(service);
    }
}
