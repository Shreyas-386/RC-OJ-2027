
package com.oj.rc.controller;

import com.oj.rc.dto.WebhookRequest;
import com.oj.rc.service.SseService;
import com.oj.rc.service.WebhookService;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/webhook")
public class WebhookController {

    private final WebhookService webhookService;
    private final SseService sseService;

    public WebhookController(
            WebhookService webhookService,
            SseService sseService) {

        this.webhookService = webhookService;
        this.sseService = sseService;
    }

    // Run webhook
    @PostMapping("/run")
    public Map<String, Object> runWebhook(
            @RequestBody WebhookRequest request) {

        validateRequest(request);

        sseService.sendEvent(
                request.submissionId(),
                Map.of(
                        "status", request.status(),
                        "message", valueOrEmpty(request.message()),
                        "user_output", valueOrEmpty(request.userOutput())
                )
        );

        return Map.of(
                "success", true,
                "message", "Run webhook processed successfully"
        );
    }

    // System webhook
    @PostMapping("/system")
    public Map<String, Object> systemWebhook(
            @RequestBody WebhookRequest request) {

        validateRequest(request);

        sseService.sendEvent(
                request.submissionId(),
                Map.of(
                        "status", request.status(),
                        "message", valueOrEmpty(request.message()),
                        "expected_output", valueOrEmpty(request.expectedOutput()),
                        "user_output", valueOrEmpty(request.userOutput())
                )
        );

        return Map.of(
                "message", "System webhook processed successfully."
        );
    }

    // Submit webhook
    @PostMapping("/submit")
    public Map<String, Object> submitWebhook(
            @RequestBody WebhookRequest request) {

        validateRequest(request);

        if (request.score() == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "score is required"
            );
        }

        webhookService.processSubmit(request);

        sseService.sendEvent(
                request.submissionId(),
                Map.of(
                        "status", request.status(),
                        "message", valueOrEmpty(request.message()),
                        "score", request.score(),
                        "total_test_case",
                        request.totalTestCase() == null
                                ? 0 : request.totalTestCase(),
                        "failed_test_case",
                        valueOrEmpty(request.failedTestCase())
                )
        );

        return Map.of(
                "success", true,
                "message", "Submit webhook processed successfully"
        );
    }

    // Common validation
    private void validateRequest(WebhookRequest request) {

        if (request == null
                || !StringUtils.hasText(request.submissionId())
                || !StringUtils.hasText(request.status())) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "submission_id and status are required"
            );
        }
    }

    private String valueOrEmpty(String value) {
        return value == null ? "" : value;
    }
}
