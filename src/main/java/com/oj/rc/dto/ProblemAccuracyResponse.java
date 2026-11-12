package com.oj.rc.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Accepted / total submissions of one problem.
 * The two counts are text on purpose: the Node API ran a SQL COUNT through the PostgreSQL driver,
 * which returns counts as strings ("3"), and the frontend receives them like that today.
 */
public record ProblemAccuracyResponse(
        @JsonProperty("problem_id") Integer problemId,
        @JsonProperty("total_submissions") String totalSubmissions,
        @JsonProperty("accepted_submissions") String acceptedSubmissions,
        String accuracy) {
}
