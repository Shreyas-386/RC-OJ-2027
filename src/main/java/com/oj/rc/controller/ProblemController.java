package com.oj.rc.controller;

import com.oj.rc.dto.ProblemAccuracyResponse;
import com.oj.rc.dto.ProblemDetailResponse;
import com.oj.rc.dto.ProblemRequest;
import com.oj.rc.dto.SampleRequest;
import com.oj.rc.security.JwtUser;
import com.oj.rc.service.ProblemService;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Replaces problemroutes.js.
 * Reading needs any valid token. Creating, changing and deleting needs an admin token (see SecurityConfig).
 */
@RestController
@RequestMapping("/problems")
public class ProblemController {

    private final ProblemService problemService;

    public ProblemController(ProblemService problemService) {
        this.problemService = problemService;
    }

    @PostMapping("/create")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> createProblem(@RequestBody ProblemRequest request) {
        return Map.of("message", "Problem created", "problem", problemService.createProblem(request));
    }

    // Express answered both /problems and /problems/
    @GetMapping({"", "/"})
    public List<ProblemDetailResponse> getAllProblems(@AuthenticationPrincipal JwtUser currentUser) {
        return problemService.getProblemsForUser(currentUser);
    }

    @GetMapping("/accuracy")
    public List<ProblemAccuracyResponse> getAllProblemsAccuracy(@AuthenticationPrincipal JwtUser currentUser) {
        return problemService.getAccuracy(currentUser);
    }

    @GetMapping("/{id}")
    public ProblemDetailResponse getProblemById(@PathVariable Integer id) {
        return problemService.getProblem(id);
    }

    @PutMapping("/{id}")
    public Map<String, Object> updateProblem(@PathVariable Integer id, @RequestBody ProblemRequest request) {
        return Map.of("message", "Problem updated successfully", "problem", problemService.updateProblem(id, request));
    }

    // Here {id} is the id of the problem
    @PostMapping("/{id}/samples")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> addSample(@PathVariable Integer id, @RequestBody SampleRequest request) {
        return Map.of("message", "Sample added", "sample", problemService.addSample(id, request));
    }

    @DeleteMapping("/{id}")
    public Map<String, Object> deleteProblem(@PathVariable Integer id) {
        problemService.deleteProblem(id);
        return Map.of("message", "Problem deleted");
    }

    // Strange but kept from Node: on this URL {id} is the id of the SAMPLE, not of the problem
    @PutMapping("/{id}/samples")
    public Map<String, Object> updateSample(@PathVariable("id") Integer sampleId, @RequestBody SampleRequest request) {
        return Map.of("message", "Sample updated successfully", "sample", problemService.updateSample(sampleId, request));
    }
}
