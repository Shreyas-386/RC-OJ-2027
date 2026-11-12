package com.oj.rc.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.oj.rc.entity.Problem;
import com.oj.rc.entity.ProblemSample;
import java.util.List;

/**
 * A full problem. "samples" is only written to the JSON when the list is given
 * (problem list and single problem), not after create or update, like in the Node API.
 */
public record ProblemDetailResponse(
        Integer id,
        String title,
        String description,
        Integer score,
        @JsonProperty("input_format") String inputFormat,
        @JsonProperty("output_format") String outputFormat,
        String constraints,
        @JsonProperty("isjunior") boolean junior,
        @JsonProperty("time_limit") Integer timeLimit,
        @JsonProperty("memory_limit") Integer memoryLimit,
        @JsonProperty("event_id") Integer eventId,
        @JsonInclude(JsonInclude.Include.NON_NULL) List<SampleResponse> samples) {

    public static ProblemDetailResponse from(Problem problem) {
        return build(problem, null);
    }

    public static ProblemDetailResponse from(Problem problem, List<ProblemSample> samples) {
        return build(problem, samples.stream().map(SampleResponse::from).toList());
    }

    private static ProblemDetailResponse build(Problem problem, List<SampleResponse> samples) {
        return new ProblemDetailResponse(
                problem.getId(),
                problem.getTitle(),
                problem.getDescription(),
                problem.getScore(),
                problem.getInputFormat(),
                problem.getOutputFormat(),
                problem.getConstraints(),
                problem.isJunior(),
                problem.getTimeLimit(),
                problem.getMemoryLimit(),
                problem.getEventId(),
                samples);
    }
}
