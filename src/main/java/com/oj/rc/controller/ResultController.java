package com.oj.rc.controller;

import com.oj.rc.dto.ResultResponse;
import com.oj.rc.security.JwtUser;
import com.oj.rc.service.ResultService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Replaces resultRoutes.js. Any valid token is enough, the team is taken from the token. */
@RestController
@RequestMapping("/result")
public class ResultController {

    private final ResultService resultService;

    public ResultController(ResultService resultService) {
        this.resultService = resultService;
    }

    // Express answered both /result and /result/
    @GetMapping({"", "/"})
    public ResultResponse getTeamResult(@AuthenticationPrincipal JwtUser currentUser) {
        return resultService.getTeamResult(currentUser);
    }
}
