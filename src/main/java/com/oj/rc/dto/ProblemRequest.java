package com.oj.rc.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/**
 * Body of "create problem" and "update problem".
 * On update every field is optional: what is missing keeps its old value.
 * "samples" (optional) are the example inputs/outputs shown with the problem.
 */
public record ProblemRequest(
        String title,
        String description,
        Integer score,
        @JsonProperty("input_format") String inputFormat,
        @JsonProperty("output_format") String outputFormat,
        String constraints,
        @JsonProperty("isjunior") Boolean junior,
        @JsonProperty("time_limit") Integer timeLimit,
        @JsonProperty("memory_limit") Integer memoryLimit,
        @JsonProperty("event_id") Integer eventId,
        List<SampleRequest> samples) {
}
