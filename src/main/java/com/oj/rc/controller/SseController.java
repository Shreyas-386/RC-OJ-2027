
package com.oj.rc.controller;

import com.oj.rc.service.SseService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/submission")
public class SseController {

    private final SseService sseService;

    public SseController(SseService sseService) {
        this.sseService = sseService;
    }

    @GetMapping(
            value = "/sse/{submissionId}",
            produces = MediaType.TEXT_EVENT_STREAM_VALUE
    )
    public SseEmitter registerConnection(
            @PathVariable String submissionId) {

        return sseService.registerConnection(submissionId);
    }
}
