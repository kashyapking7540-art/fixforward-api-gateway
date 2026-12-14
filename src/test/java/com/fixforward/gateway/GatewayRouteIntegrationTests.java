package com.fixforward.gateway;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = "fixforward.rate-limit.capacity=1000")
class GatewayRouteIntegrationTests {
    private static final AtomicReference<String> forwardedPath = new AtomicReference<>();
    private static final AtomicReference<String> forwardedAuthorization = new AtomicReference<>();
    private static final AtomicReference<String> forwardedBody = new AtomicReference<>();
    private static final AtomicReference<String> forwardedUserId = new AtomicReference<>();
    private static final AtomicReference<String> forwardedCustomerId = new AtomicReference<>();
    private static final AtomicReference<String> forwardedTechnicianId = new AtomicReference<>();
    private static final AtomicReference<String> forwardedRoles = new AtomicReference<>();
    private static final HttpServer upstream;
    private static final int upstreamPort;

    static {
        try {
            upstream = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            upstream.createContext("/", exchange -> {
                forwardedPath.set(exchange.getRequestURI().toString());
                forwardedAuthorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
                forwardedBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                forwardedUserId.set(exchange.getRequestHeaders().getFirst("X-Authenticated-User-Id"));
                forwardedCustomerId.set(exchange.getRequestHeaders().getFirst("X-Authenticated-Customer-Id"));
                forwardedTechnicianId.set(exchange.getRequestHeaders().getFirst("X-Authenticated-Technician-Id"));
                forwardedRoles.set(exchange.getRequestHeaders().getFirst("X-Authenticated-Roles"));
                byte[] response = "{\"status\":\"forwarded\"}".getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, response.length);
                try (var output = exchange.getResponseBody()) {
                    output.write(response);
                }
            });
            upstream.start();
            upstreamPort = upstream.getAddress().getPort();
        } catch (Exception exception) {
            throw new ExceptionInInitializerError(exception);
        }
    }

    @LocalServerPort
    private int gatewayPort;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @DynamicPropertySource
    static void routeDestinations(DynamicPropertyRegistry registry) {
        String destination = "http://127.0.0.1:" + upstreamPort;
        registry.add("fixforward.routes.identity", () -> destination);
        registry.add("fixforward.routes.product", () -> destination);
        registry.add("fixforward.routes.document", () -> destination);
        registry.add("fixforward.routes.repair", () -> destination);
        registry.add("fixforward.routes.quotation", () -> destination);
        registry.add("fixforward.routes.lifecycle", () -> destination);
        registry.add("fixforward.routes.notification", () -> destination);
        registry.add("fixforward.routes.provider", () -> destination);
        registry.add("fixforward.routes.matching", () -> destination);
        registry.add("fixforward.routes.booking", () -> destination);
        registry.add("fixforward.routes.ai", () -> destination);
    }

    @BeforeEach
    void resetCaptureAndConfigureValidToken() {
        forwardedPath.set(null);
        forwardedAuthorization.set(null);
        forwardedBody.set(null);
        forwardedUserId.set(null);
        forwardedCustomerId.set(null);
        forwardedTechnicianId.set(null);
        forwardedRoles.set(null);
        Jwt validJwt = Jwt.withTokenValue("customer-test-token")
            .header("alg", "RS256")
            .subject("customer@example.com")
            .issuer("http://localhost:8080")
            .audience(List.of("fixforward-api"))
            .issuedAt(Instant.now())
            .expiresAt(Instant.now().plusSeconds(300))
            .claim("roles", List.of("ROLE_CUSTOMER"))
            .claim("userId", "customer-1")
            .build();
        when(jwtDecoder.decode("customer-test-token")).thenReturn(validJwt);
        Jwt providerJwt = Jwt.withTokenValue("provider-test-token")
            .header("alg", "RS256")
            .subject("provider@example.com")
            .issuer("http://localhost:8080")
            .audience(List.of("fixforward-api"))
            .issuedAt(Instant.now())
            .expiresAt(Instant.now().plusSeconds(300))
            .claim("roles", List.of("ROLE_PROVIDER"))
            .claim("userId", "provider-user-1")
            .build();
        when(jwtDecoder.decode("provider-test-token")).thenReturn(providerJwt);
        Jwt technicianJwt = Jwt.withTokenValue("technician-test-token")
            .header("alg", "RS256")
            .subject("technician@example.com")
            .issuer("http://localhost:8080")
            .audience(List.of("fixforward-api"))
            .issuedAt(Instant.now())
            .expiresAt(Instant.now().plusSeconds(300))
            .claim("roles", List.of("ROLE_TECHNICIAN"))
            .claim("userId", "technician-user-1")
            .claim("technicianId", "technician-entity-1")
            .build();
        when(jwtDecoder.decode("technician-test-token")).thenReturn(technicianJwt);
        Jwt unlinkedTechnicianJwt = Jwt.withTokenValue("technician-unlinked-test-token")
            .header("alg", "RS256")
            .subject("unlinked-technician@example.com")
            .issuer("http://localhost:8080")
            .audience(List.of("fixforward-api"))
            .issuedAt(Instant.now())
            .expiresAt(Instant.now().plusSeconds(300))
            .claim("roles", List.of("ROLE_TECHNICIAN"))
            .claim("userId", "technician-user-2")
            .build();
        when(jwtDecoder.decode("technician-unlinked-test-token")).thenReturn(unlinkedTechnicianJwt);
        when(jwtDecoder.decode("invalid-token")).thenThrow(new BadJwtException("Invalid test token"));
    }

    @AfterAll
    static void stopUpstream() {
        upstream.stop(0);
    }

    @Test
    void forwardsProductRequestPathQueryBodyAndCustomerBearerToken() {
        String body = "{\"name\":\"Washer\",\"serialNumber\":\"W-1\"}";
        HttpRequest request = HttpRequest.newBuilder(URI.create(
                        gatewayUrl("/api/products/product-1/passport?includeHistory=true")))
                .header("Authorization", "Bearer customer-test-token")
                .header("Content-Type", "application/json")
                .header("X-Request-ID", "r1-test-001")
                .header("X-Authenticated-Customer-Id", "spoofed-customer")
                .header("X-Authenticated-Technician-Id", "spoofed-technician")
                .header("X-Authenticated-User-Id", "spoofed-user")
                .header("X-Authenticated-Roles", "ROLE_ADMIN")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();

        HttpResponse<String> response = send(request);
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(forwardedPath.get()).isEqualTo("/api/products/product-1/passport?includeHistory=true");
        assertThat(forwardedAuthorization.get()).isEqualTo("Bearer customer-test-token");
        assertThat(forwardedBody.get()).isEqualTo(body);
        assertThat(forwardedUserId.get()).isEqualTo("customer-1");
        assertThat(forwardedCustomerId.get()).isEqualTo("customer-1");
        assertThat(forwardedTechnicianId.get()).isNull();
        assertThat(forwardedRoles.get()).isEqualTo("ROLE_CUSTOMER");
        assertThat(response.headers().firstValue("X-Request-ID")).contains("r1-test-001");
    }

    @Test
    void injectsTechnicianIdentityOnlyFromVerifiedTechnicianJwt() {
        HttpRequest request = HttpRequest.newBuilder(URI.create(
                        gatewayUrl("/api/v1/repair-requests/repair-1")))
                .header("Authorization", "Bearer technician-test-token")
                .header("X-Authenticated-Technician-Id", "spoofed-technician")
                .header("X-Authenticated-Customer-Id", "spoofed-customer")
                .GET()
                .build();

        HttpResponse<String> response = send(request);
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(forwardedUserId.get()).isEqualTo("technician-user-1");
        assertThat(forwardedTechnicianId.get()).isEqualTo("technician-entity-1");
        assertThat(forwardedCustomerId.get()).isNull();
        assertThat(forwardedRoles.get()).isEqualTo("ROLE_TECHNICIAN");
    }

    @Test
    void doesNotTreatIdentityUserIdAsTechnicianEntityIdWhenNoLinkClaimExists() {
        HttpRequest request = HttpRequest.newBuilder(URI.create(
                        gatewayUrl("/api/v1/repair-requests/repair-1")))
                .header("Authorization", "Bearer technician-unlinked-test-token")
                .header("X-Authenticated-Technician-Id", "spoofed-technician")
                .GET()
                .build();

        HttpResponse<String> response = send(request);
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(forwardedUserId.get()).isEqualTo("technician-user-2");
        assertThat(forwardedTechnicianId.get()).isNull();
    }

    @Test
    void rejectsProtectedRoutesWithoutBearerToken() {
        HttpResponse<String> response = send(HttpRequest.newBuilder(
            URI.create(gatewayUrl("/api/products"))).GET().build());
        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.body()).contains("\"error\":\"UNAUTHORIZED\"");
        assertThat(response.headers().firstValue("X-Request-ID")).isPresent();
        assertThat(forwardedPath.get()).isNull();
    }

    @Test
    void rejectsInvalidBearerToken() {
        HttpRequest request = HttpRequest.newBuilder(URI.create(gatewayUrl("/api/products")))
            .header("Authorization", "Bearer invalid-token").GET().build();
        HttpResponse<String> response = send(request);
        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.body()).contains("UNAUTHORIZED");
        assertThat(forwardedPath.get()).isNull();
    }

    @Test
    void permitsPublicIdentityRegistrationAndOAuthEndpoints() {
        HttpResponse<String> registration = send(HttpRequest.newBuilder(
            URI.create(gatewayUrl("/api/v1/identity/register")))
            .header("X-Authenticated-Customer-Id", "spoofed-customer")
            .POST(HttpRequest.BodyPublishers.ofString("{}")).build());
        assertThat(registration.statusCode()).isEqualTo(200);
        assertThat(forwardedPath.get()).isEqualTo("/api/v1/identity/register");
        assertThat(forwardedCustomerId.get()).isNull();

        forwardedPath.set(null);
        HttpResponse<String> providerRegistration = send(HttpRequest.newBuilder(
            URI.create(gatewayUrl("/api/v1/identity/register/provider")))
            .POST(HttpRequest.BodyPublishers.ofString("{}")).build());
        assertThat(providerRegistration.statusCode()).isEqualTo(200);
        assertThat(forwardedPath.get()).isEqualTo("/api/v1/identity/register/provider");

        forwardedPath.set(null);
        HttpResponse<String> jwks = send(HttpRequest.newBuilder(
            URI.create(gatewayUrl("/oauth2/jwks"))).GET().build());
        assertThat(jwks.statusCode()).isEqualTo(200);
        assertThat(forwardedPath.get()).isEqualTo("/oauth2/jwks");
    }

    @Test
    void forwardsNotificationRequestsAndCustomerAuthorization() {
        HttpRequest request = HttpRequest.newBuilder(URI.create(
                gatewayUrl("/api/v1/notifications?limit=5")))
            .header("Authorization", "Bearer customer-test-token")
            .GET().build();

        HttpResponse<String> response = send(request);
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(forwardedPath.get()).isEqualTo("/api/v1/notifications?limit=5");
        assertThat(forwardedAuthorization.get()).isEqualTo("Bearer customer-test-token");
    }

    @Test
    void routesProviderAndMatchingCustomerApis() {
        HttpResponse<String> provider = send(HttpRequest.newBuilder(
                URI.create(gatewayUrl("/api/providers/me")))
                .header("Authorization", "Bearer customer-test-token")
                .GET().build());
        assertThat(provider.statusCode()).isEqualTo(200);
        assertThat(forwardedPath.get()).isEqualTo("/api/providers/me");

        forwardedPath.set(null);
        HttpResponse<String> matching = send(HttpRequest.newBuilder(
                URI.create(gatewayUrl("/api/v1/matching/repair-requests/repair-1")))
                .header("Authorization", "Bearer customer-test-token")
                .GET().build());
        assertThat(matching.statusCode()).isEqualTo(200);
        assertThat(forwardedPath.get()).isEqualTo("/api/v1/matching/repair-requests/repair-1");
    }

    @Test
    void routesProviderMatchingInboxAndPreservesAuthenticatedProviderRole() {
        HttpRequest request = HttpRequest.newBuilder(URI.create(
                gatewayUrl("/api/v1/provider/matching/repair-requests")))
                .header("Authorization", "Bearer provider-test-token")
                .header("X-Authenticated-Provider-Id", "spoofed-provider")
                .GET().build();

        HttpResponse<String> response = send(request);
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(forwardedPath.get()).isEqualTo("/api/v1/provider/matching/repair-requests");
        assertThat(forwardedAuthorization.get()).isEqualTo("Bearer provider-test-token");
        assertThat(forwardedUserId.get()).isEqualTo("provider-user-1");
        assertThat(forwardedRoles.get()).isEqualTo("ROLE_PROVIDER");
    }

    @Test
    void routesBookingAndRepairJobApisWithTrustedCustomerIdentity() {
        HttpResponse<String> response = send(HttpRequest.newBuilder(
                URI.create(gatewayUrl("/api/v1/repair-jobs/job-1/completion-report")))
                .header("Authorization", "Bearer customer-test-token")
                .header("X-Authenticated-Customer-Id", "spoofed-customer")
                .GET().build());

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(forwardedPath.get()).isEqualTo("/api/v1/repair-jobs/job-1/completion-report");
        assertThat(forwardedCustomerId.get()).isEqualTo("customer-1");
        assertThat(forwardedUserId.get()).isEqualTo("customer-1");
    }

    @Test
    void allowsConfiguredFrontendCorsPreflightWithoutForwarding() {
        HttpRequest request = HttpRequest.newBuilder(URI.create(gatewayUrl("/api/products")))
                .header("Origin", "http://localhost:5173")
                .header("Access-Control-Request-Method", "POST")
                .header("Access-Control-Request-Headers", "authorization,content-type,x-request-id")
                .method("OPTIONS", HttpRequest.BodyPublishers.noBody())
                .build();
        HttpResponse<String> response = send(request);
        assertThat(response.statusCode()).isIn(200, 204);
        assertThat(response.headers().firstValue("Access-Control-Allow-Origin"))
                .contains("http://localhost:5173");
        assertThat(forwardedPath.get()).isNull();
    }

    @Test
    void rejectsUnconfiguredCorsOrigin() {
        HttpRequest request = HttpRequest.newBuilder(URI.create(gatewayUrl("/api/products")))
            .header("Origin", "https://attacker.example")
            .header("Access-Control-Request-Method", "POST")
            .method("OPTIONS", HttpRequest.BodyPublishers.noBody()).build();
        HttpResponse<String> response = send(request);
        assertThat(response.headers().firstValue("Access-Control-Allow-Origin")).isEmpty();
        assertThat(forwardedPath.get()).isNull();
    }

    @Test
    void routesOwnerScopedCustomerConversationApisToAiService() {
        String body = "{\"question\":\"How should I maintain my washer?\"}";
        HttpRequest request = HttpRequest.newBuilder(URI.create(
                gatewayUrl("/api/v1/conversations/11111111-1111-1111-1111-111111111111/ask")))
            .header("Authorization", "Bearer customer-test-token")
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build();

        HttpResponse<String> response = send(request);
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(forwardedPath.get()).isEqualTo(
            "/api/v1/conversations/11111111-1111-1111-1111-111111111111/ask");
        assertThat(forwardedAuthorization.get()).isEqualTo("Bearer customer-test-token");
        assertThat(forwardedBody.get()).isEqualTo(body);
        assertThat(forwardedUserId.get()).isEqualTo("customer-1");
        assertThat(forwardedCustomerId.get()).isEqualTo("customer-1");
    }

    @Test
    void doesNotExposeInternalAiServiceRoutes() {
        HttpResponse<String> response = send(HttpRequest.newBuilder(
                URI.create(gatewayUrl("/api/v1/lifecycle-explanations")))
                .header("Authorization", "Bearer customer-test-token").GET().build());
        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(forwardedPath.get()).isNull();
    }

    @Test
    void exposesGatewayHealthEndpoint() {
        HttpResponse<String> response = send(HttpRequest.newBuilder(
            URI.create(gatewayUrl("/actuator/health"))).GET().build());
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("\"status\":\"UP\"");
    }

    private HttpResponse<String> send(HttpRequest request) {
        try {
            return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
        } catch (Exception exception) {
            throw new AssertionError("Gateway request failed", exception);
        }
    }

    private String gatewayUrl(String path) {
        return "http://localhost:" + gatewayPort + path;
    }
}
