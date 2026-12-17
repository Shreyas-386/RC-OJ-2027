
package com.oj.rc.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record WebhookRequest(

        @JsonProperty("submission_id")
        String submissionId,

        String status,

        String message,

        @JsonProperty("user_output")
        String userOutput,

        @JsonProperty("expected_output")
        String expectedOutput,

        @JsonProperty("total_test_case")
        Integer totalTestCase,

        @JsonProperty("failed_test_case")
        String failedTestCase,

        Integer score

) {
}
