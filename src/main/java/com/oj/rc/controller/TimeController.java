
package com.oj.rc.controller;

import com.oj.rc.dto.TimeResponse;
import com.oj.rc.security.JwtUser;
import com.oj.rc.service.TimeService;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/time")
public class TimeController {

    private final TimeService timeService;

    public TimeController(TimeService timeService) {
        this.timeService = timeService;
    }

    @GetMapping({"", "/"})
    public TimeResponse getEventWithRemainingTime(
            @AuthenticationPrincipal JwtUser currentUser) {

        return timeService.getEventWithRemainingTime(
                currentUser.eventId()
        );
    }
}
