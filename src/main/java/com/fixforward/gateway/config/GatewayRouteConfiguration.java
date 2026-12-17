package com.fixforward.gateway.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.server.mvc.filter.BeforeFilterFunctions;
import org.springframework.cloud.gateway.server.mvc.handler.HandlerFunctions;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.function.RequestPredicate;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.ServerResponse;
import com.fixforward.gateway.web.GatewayIdentityHeaderFilter;

import static org.springframework.cloud.gateway.server.mvc.handler.GatewayRouterFunctions.route;
import static org.springframework.web.servlet.function.RequestPredicates.path;

/**
 * Public customer API routes. The gateway preserves the original path,
 * query string, request body and Authorization header. Each downstream
 * service independently validates tokens and enforces resource ownership.
 */
@Configuration
public class GatewayRouteConfiguration {

    @Bean
    RouterFunction<ServerResponse> customerApiRoutes(
            @Value("${fixforward.routes.identity}") String identity,
            @Value("${fixforward.routes.product}") String product,
            @Value("${fixforward.routes.document}") String document,
            @Value("${fixforward.routes.repair}") String repair,
            @Value("${fixforward.routes.quotation}") String quotation,
            @Value("${fixforward.routes.lifecycle}") String lifecycle,
            @Value("${fixforward.routes.notification}") String notification,
            @Value("${fixforward.routes.provider}") String provider,
            @Value("${fixforward.routes.matching}") String matching,
            @Value("${fixforward.routes.booking}") String booking,
            @Value("${fixforward.routes.ai}") String ai,
            GatewayIdentityHeaderFilter identityHeaderFilter) {

        var http = HandlerFunctions.http();

        return route("identity-service")
                .route(path("/api/v1/identity/**").or(path("/oauth2/**")), http)
                .before(BeforeFilterFunctions.uri(identity))
                .filter(identityHeaderFilter)
                .build()
            .and(route("product-service")
                .route(paths("/api/products", "/api/products/**"), http)
                .before(BeforeFilterFunctions.uri(product))
                .filter(identityHeaderFilter)
                .build())
            .and(route("document-service")
                .route(paths("/api/v1/documents", "/api/v1/documents/**"), http)
                .before(BeforeFilterFunctions.uri(document))
                .filter(identityHeaderFilter)
                .build())
            .and(route("repair-request-service")
                .route(paths("/api/v1/repair-requests", "/api/v1/repair-requests/**"), http)
                .before(BeforeFilterFunctions.uri(repair))
                .filter(identityHeaderFilter)
                .build())
            .and(route("quotation-service")
                .route(paths("/api/v1/quotations", "/api/v1/quotations/**"), http)
                .before(BeforeFilterFunctions.uri(quotation))
                .filter(identityHeaderFilter)
                .build())
            .and(route("lifecycle-service")
                .route(paths("/api/v1/lifecycle-assessments", "/api/v1/lifecycle-assessments/**"), http)
                .before(BeforeFilterFunctions.uri(lifecycle))
                .filter(identityHeaderFilter)
                .build())
            .and(route("notification-service")
                .route(paths("/api/v1/notifications", "/api/v1/notifications/**"), http)
                .before(BeforeFilterFunctions.uri(notification))
                .filter(identityHeaderFilter)
                .build())
            .and(route("provider-service")
                .route(paths("/api/providers", "/api/providers/**"), http)
                .before(BeforeFilterFunctions.uri(provider))
                .filter(identityHeaderFilter)
                .build())
            .and(route("provider-complaint-service")
                .route(paths("/api/v1/complaints", "/api/v1/complaints/**"), http)
                .before(BeforeFilterFunctions.uri(provider))
                .filter(identityHeaderFilter)
                .build())
            .and(route("matching-service")
                .route(path("/api/v1/matching/**").or(path("/api/v1/provider/matching/**")), http)
                .before(BeforeFilterFunctions.uri(matching))
                .filter(identityHeaderFilter)
                .build())
            .and(route("booking-job-service")
                .route(paths("/api/v1/bookings", "/api/v1/bookings/**")
                    .or(paths("/api/v1/repair-jobs", "/api/v1/repair-jobs/**")), http)
                .before(BeforeFilterFunctions.uri(booking))
                .filter(identityHeaderFilter)
                .build())
            .and(route("ai-service-customer-assistants")
                .route(paths("/api/v1/conversations", "/api/v1/conversations/**")
                    .or(paths("/api/v1/product-passport", "/api/v1/product-passport/**"))
                    .or(paths("/api/v1/repair-progress", "/api/v1/repair-progress/**"))
                    .or(paths("/api/v1/maintenance-recommendations", "/api/v1/maintenance-recommendations/**")), http)
                .before(BeforeFilterFunctions.uri(ai))
                .filter(identityHeaderFilter)
                .build())
;
    }

    private RequestPredicate paths(String root, String descendants) {
        return path(root).or(path(descendants));
    }
}
