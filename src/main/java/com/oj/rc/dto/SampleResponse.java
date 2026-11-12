package com.oj.rc.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.oj.rc.entity.ProblemSample;

public record SampleResponse(
        Integer id,
        @JsonProperty("problem_id") Integer problemId,
        String input,
        String output,
        String explanation) {

    public static SampleResponse from(ProblemSample sample) {
        return new SampleResponse(
                sample.getId(),
                sample.getProblemId(),
                sample.getInput(),
                sample.getOutput(),
                sample.getExplanation());
    }
}
