package ru.lenta.spring.bank.gateway;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;
import reactor.netty.DisposableServer;
import reactor.netty.http.server.HttpServer;

import java.util.ArrayList;
import java.util.List;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"spring.config.location=classpath:gateway-routes.yaml", "spring.cloud.consul.enabled=false"})
class GatewayRoutesTest {

    private static final String AUTHORIZATION = "Bearer test-user-token";
    private static final List<DisposableServer> servers = new ArrayList<>();

    @Autowired
    private WebTestClient client;

    @DynamicPropertySource
    static void registerServices(DynamicPropertyRegistry registry) {
        for (String service : List.of("accounts", "cash", "transfer")) {
            DisposableServer server = HttpServer.create().host("127.0.0.1").port(0)
                    .handle((request, response) -> {
                        if (!AUTHORIZATION.equals(request.requestHeaders().get(HttpHeaders.AUTHORIZATION))) {
                            return response.status(401).send();
                        }
                        return response.sendString(Mono.just(service + " " + request.method() + " " + request.uri()));
                    })
                    .bindNow();
            servers.add(server);
            registry.add("spring.cloud.discovery.client.simple.instances." + service + "[0].uri",
                    () -> "http://127.0.0.1:" + server.port());
        }
    }

    @AfterAll
    static void stopServices() {
        servers.forEach(DisposableServer::disposeNow);
    }

    @ParameterizedTest
    @CsvSource({
            "GET, /api/accounts/me, accounts",
            "PUT, /api/accounts/me, accounts",
            "GET, /api/accounts/recipients, accounts",
            "POST, /api/cash, cash",
            "POST, /api/transfers, transfer"
    })
    void forwardsRequestWithUserToken(String method, String path, String service) {
        client.method(HttpMethod.valueOf(method)).uri(path)
                .header(HttpHeaders.AUTHORIZATION, AUTHORIZATION)
                .exchange()
                .expectStatus().isOk()
                .expectBody(String.class).isEqualTo(service + " " + method + " " + path);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/internal/accounts", "/internal/accounts/cash", "/internal/accounts/transfers",
            "/internal/notifications", "/api/accounts/internal", "/api/notifications"})
    void skipsInternalRoutes(String path) {
        client.post().uri(path)
                .header(HttpHeaders.AUTHORIZATION, AUTHORIZATION)
                .exchange()
                .expectStatus().isNotFound();
    }
}
