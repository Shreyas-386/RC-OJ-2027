package com.oj.rc.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * The result of one team: rank, score and statistics.
 * problems_solved is text on purpose, see ProblemAccuracyResponse (it comes from a SQL COUNT in Node).
 */
public record ResultResponse(
        String teamname,
        @JsonProperty("isjunior") boolean junior,
        int rank,
        @JsonProperty("total_score") Integer totalScore,
        @JsonProperty("total_submissions") Integer totalSubmissions,
        @JsonProperty("problems_solved") String problemsSolved,
        String accuracy) {
}
