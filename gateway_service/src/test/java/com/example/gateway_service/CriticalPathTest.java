package com.example.gateway_service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

public class CriticalPathTest {


    private static final String BASE_URL =
            System.getProperty("baseUrl", "http://localhost:8090");

    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void eventAttendanceAndPurchase() throws Exception {

        String adminToken = login(301);
        String proforgToken = login(2);
        String studentToken = login(1);

        long initialBalance = balance(studentToken);
        LocalDateTime now = LocalDateTime.now().withNano(0);

        // 1. Профорг отправляет заявку.
        JsonNode event = request(
                "POST", "/api/v1/events", proforgToken,
                Map.of(
                        "title", "Тестовое мероприятие " + UUID.randomUUID(),
                        "description", "Проверка критического пути",
                        "shortDescription", "Краткое описание",
                        "startAt", "2026-11-20T10:38:45.631Z",
                        "endAt", "2027-12-20T10:38:45.631Z",
                        "ownerId", 2,
                        "schoolId", 8,
                        "requestedPointsPerAttendee", 50,
                        "registrationRequired", false
                ),
                201
        );

        String eventId = event.required("eventId").asText();
        System.out.println("[OK] Заявка создана: " + eventId);

        // 2. Администратор подтверждает мероприятие.
        JsonNode approved = request(
                "POST",
                "/api/v1/events/" + eventId + "/accept",
                adminToken,
                Map.of("pointsPerAttendee", 50),
                200
        );

        assertEquals("PUBLISHED", approved.required("status").asText());
        assertEquals(
                "APPROVED",
                approved.required("moderationStatus").asText()
        );
        System.out.println("[OK] Мероприятие подтверждено");

        // 3. Пользователь видит мероприятие в каталоге.
        JsonNode catalog = request(
                "GET", "/api/v1/events", studentToken, null, 200
        );

        assertTrue(catalog.isArray(), "Ожидался массив мероприятий");

        boolean found = false;
        for (JsonNode item : catalog) {
            if (eventId.equals(item.path("eventId").asText())) {
                found = true;
                break;
            }
        }

        assertTrue(found, "Опубликованное мероприятие отсутствует в каталоге");
        System.out.println("[OK] Мероприятие доступно пользователю");

        // 4. Организатор получает QR, пользователь выполняет чек-ин.
        JsonNode qr = request(
                "GET",
                "/api/v1/qr/events/" + eventId,
                proforgToken,
                null,
                200
        );

        request(
                "POST", "/api/v1/check-ins", studentToken,
                Map.of(
                        "type", "SELF_SCAN",
                        "qrPayload", qr.required("payload").asText()
                ),
                201
        );
        System.out.println("[OK] Чек-ин выполнен");

        // 5. Проверяется именно увеличение баланса.
        assertEquals(
                initialBalance + 50,
                balance(studentToken),
                "За посещение должны начислиться 50 баллов"
        );
        System.out.println("[OK] Начислены 50 баллов");

        // 6. Администратор создаёт товар за 20 баллов.
        JsonNode product = request(
                "POST", "/api/v1/products", adminToken,
                Map.of(
                        "title", "Тестовый товар " + UUID.randomUUID(),
                        "description", "Товар для проверки критического пути",
                        "price", 20,
                        "variants", List.of(
                                Map.of("stock", 10)
                        )
                ),
                201
        );

        String variantId = product
                .required("variants")
                .get(0)
                .required("variantId")
                .asText();

        System.out.println("[OK] Администратор создал товар");

        // 7. Пользователь покупает подготовленный товар за 20 баллов.
        JsonNode purchase = request(
                "POST", "/api/v1/purchases", studentToken,
                Map.of("variantId", variantId, "count", 1),
                201
        );

        assertEquals(
                "CONFIRMED",
                purchase.required("status").asText()
        );
        assertEquals(20, purchase.required("amount").asLong());
        System.out.println("[OK] Покупка подтверждена");

        // 8. Проверяется итоговое изменение баланса.
        assertEquals(
                initialBalance + 30,
                balance(studentToken)
        );

        System.out.println("[OK] Списаны 20 баллов");
        System.out.println("КРИТИЧЕСКИЙ ПУТЬ ПРОЙДЕН");
    }

    private String login(long lichnostId) throws Exception {
        return request(
                "POST", "/api/v1/auth/login", null,
                Map.of("lichnostId", lichnostId),
                200
        ).required("accessToken").asText();
    }

    private long balance(String token) throws Exception {
        return request(
                "GET", "/api/v1/wallets/me", token, null, 200
        ).required("balance").asLong();
    }

    private JsonNode request(
            String method,
            String path,
            String token,
            Object body,
            int expectedStatus
    ) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(BASE_URL + path))
                .timeout(Duration.ofSeconds(30))
                .header("Accept", "application/json");

        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }

        if (body == null) {
            builder.method(method, HttpRequest.BodyPublishers.noBody());
        } else {
            builder.header("Content-Type", "application/json");
            builder.method(
                    method,
                    HttpRequest.BodyPublishers.ofString(
                            json.writeValueAsString(body)
                    )
            );
        }

        HttpResponse<String> response = client.send(
                builder.build(),
                HttpResponse.BodyHandlers.ofString()
        );

        if (response.statusCode() != expectedStatus) {
            System.out.println("Ошибка: " + method + " " + path);

            // Ответ авторизации может содержать токены.
            if (!path.startsWith("/api/v1/auth/")) {
                System.out.println("Ответ сервера: " + response.body());
            }
        }

        // Не выводим тело login-ответа: оно содержит токены.
        assertEquals(
                expectedStatus,
                response.statusCode(),
                method + " " + path + ": неожиданный HTTP-статус"
        );

        return response.body().isBlank()
                ? json.nullNode()
                : json.readTree(response.body());
    }
}
