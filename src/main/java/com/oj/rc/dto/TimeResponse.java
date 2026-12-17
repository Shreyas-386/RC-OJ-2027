
package com.oj.rc.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;

public record TimeResponse(
        Integer id,
        String name,

        @JsonProperty("start_time")
        Instant startTime,

        @JsonProperty("end_time")
        Instant endTime,

        Long remainingMs,

        @JsonProperty("is_active")
        boolean active,

        @JsonProperty("remaining_time")
        String remainingTime
) {
}
