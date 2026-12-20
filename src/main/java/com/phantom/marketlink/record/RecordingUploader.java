package com.phantom.marketlink.record;

import com.google.gson.JsonObject;
import com.phantom.marketlink.PhantomMarketLink;
import com.phantom.marketlink.config.LinkConfig;
import com.phantom.marketlink.gui.LinkMessages;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

// Uploads a recorded replay; the status code is what the player is told.
final class RecordingUploader {

    private final LinkConfig config;
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .build();

    RecordingUploader(LinkConfig config) {
        this.config = config;
    }

    void upload(String slug, JsonObject body) throws IOException, InterruptedException {
        String token = config.sessionToken();
        if (token == null || token.isBlank()) {
            LinkMessages.info("phantom_market_link.record.not_logged_in");
            return;
        }
        HttpRequest req = HttpRequest.newBuilder(URI.create(config.baseUrl() + "/api/mod/recordings"))
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "application/json")
                .timeout(Duration.ofSeconds(30))
                .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                .build();
        int status = http.send(req, HttpResponse.BodyHandlers.discarding()).statusCode();
        switch (status) {
            case 200 -> LinkMessages.success("phantom_market_link.record.sent", slug);
            case 401 -> LinkMessages.info("phantom_market_link.message.session_expired");
            case 404 -> LinkMessages.info("phantom_market_link.record.err.not_found");
            case 409 -> LinkMessages.info("phantom_market_link.record.err.mismatch");
            case 412 -> LinkMessages.info("phantom_market_link.record.err.no_render");
            case 413 -> LinkMessages.info("phantom_market_link.record.err.too_long");
            case 429 -> LinkMessages.info("phantom_market_link.record.err.rate");
            default -> {
                PhantomMarketLink.LOGGER.warn("Recording refused with HTTP {}", status);
                LinkMessages.info("phantom_market_link.record.err.failed", "HTTP " + status);
            }
        }
    }
}
