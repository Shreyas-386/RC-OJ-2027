package com.oj.rc.dto;

/** One example input/output of a problem. Used inside ProblemRequest and by the sample endpoints. */
public record SampleRequest(String input, String output, String explanation) {
}
