package com.br.document.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.br.common.client.FeignCommonConfig;
import com.br.common.client.InternalApiException;
import com.br.common.error.BusinessException;
import com.br.common.error.CommonErrorCode;
import com.br.document.dto.PartyResponse;
import com.sun.net.httpserver.HttpServer;
import feign.RetryableException;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.http.converter.autoconfigure.HttpMessageConvertersAutoConfiguration;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.openfeign.FeignAutoConfiguration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

// 오류 변환과 시간 제한은 Feign 설정이 하는 일이라 Mockito 대역으로는 볼 수 없다. 실제 HTTP를 받는 가짜 contract 서버를 띄운다
@SpringBootTest(classes = FeignCommonConfig.class, webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = "SERVICE_TOKEN=test-service-token")
@ImportAutoConfiguration({FeignAutoConfiguration.class, JacksonAutoConfiguration.class,
        HttpMessageConvertersAutoConfiguration.class})
class ContractClientTest {

    private static final AtomicInteger calls = new AtomicInteger();
    private static volatile int status;
    private static volatile String body;
    private static volatile long delayMillis;
    private static volatile String uri;
    private static volatile String token;
    private static final HttpServer server = startServer();

    private final ContractClient contractClient;

    ContractClientTest(@Autowired ContractClient contractClient) {
        this.contractClient = contractClient;
    }

    @DynamicPropertySource
    static void contractBaseUrl(DynamicPropertyRegistry registry) {
        registry.add("br.contract.base-url", () -> "http://127.0.0.1:" + server.getAddress().getPort());
    }

    @BeforeEach
    void setUp() {
        calls.set(0);
        status = 200;
        // 명세 INT-CTR-02의 응답 필드 전부. document가 받지 않는 필드도 넣는다
        body = """
                {"isParty":true,"role":"BORROWER","status":"SIGNING","disbursed":false,"docHash":"3f0c"}""";
        delayMillis = 0;
    }

    @AfterAll
    static void stopServer() {
        server.stop(0);
    }

    @Test
    void 서비스_토큰을_실어_부르고_당사자와_원문_지문을_받는다() {
        assertThat(contractClient.getParty(42L, 7L)).isEqualTo(new PartyResponse(true, "SIGNING", "3f0c"));
        assertThat(uri).isEqualTo("/internal/contracts/42/parties?userId=7");
        assertThat(token).isEqualTo("test-service-token");
    }

    @Test
    void 당사자가_아니면_지문_없이_false를_받는다() {
        body = """
                {"isParty":false,"role":null,"status":null,"disbursed":false,"docHash":null}""";

        assertThat(contractClient.getParty(42L, 7L)).isEqualTo(new PartyResponse(false, null, null));
    }

    @Test
    void contract에_새_상태가_생겨도_읽는다() {
        body = """
                {"isParty":true,"role":"LENDER","status":"BRAND_NEW","disbursed":false}""";

        assertThat(contractClient.getParty(42L, 7L).isParty()).isTrue();
    }

    @Test
    void 없는_계약이면_contract가_준_404를_그대로_싣는다() {
        status = 404;
        body = """
                {"code":"CONTRACT_NOT_FOUND","message":"약속을 찾을 수 없어요.","traceId":"t"}""";

        assertThatThrownBy(() -> contractClient.getParty(42L, 7L))
                .isInstanceOfSatisfying(InternalApiException.class, e -> {
                    assertThat(e.is("CONTRACT_NOT_FOUND")).isTrue();
                    assertThat(e.getErrorCode().status().value()).isEqualTo(404);
                });
    }

    @Test
    void contract가_5xx면_503_UPSTREAM_UNAVAILABLE이고_다시_부르지_않는다() {
        status = 500;

        assertThatThrownBy(() -> contractClient.getParty(42L, 7L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(CommonErrorCode.UPSTREAM_UNAVAILABLE));
        assertThat(calls).hasValue(1);
    }

    @Test
    @Timeout(10)
    void 응답이_2초를_넘으면_끊고_다시_부르지_않는다() {
        delayMillis = 3_000;

        // common의 GlobalExceptionHandler가 503 UPSTREAM_UNAVAILABLE로 바꾸는 예외다
        assertThatThrownBy(() -> contractClient.getParty(42L, 7L)).isInstanceOf(RetryableException.class);
        assertThat(calls).hasValue(1);
    }

    private static HttpServer startServer() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", exchange -> {
                calls.incrementAndGet();
                uri = exchange.getRequestURI().toString();
                token = exchange.getRequestHeaders().getFirst("X-Service-Token");
                sleep(delayMillis);
                byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(status, bytes.length);
                exchange.getResponseBody().write(bytes);
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
