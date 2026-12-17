
package com.oj.rc.service;

import com.oj.rc.dto.WebhookRequest;
import com.oj.rc.entity.Leaderboard;
import com.oj.rc.entity.Problem;
import com.oj.rc.entity.Submission;
import com.oj.rc.exception.ApiException;
import com.oj.rc.repository.LeaderboardRepository;
import com.oj.rc.repository.ProblemRepository;
import com.oj.rc.repository.SubmissionRepository;

import java.time.Instant;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class WebhookService {

    private final SubmissionRepository submissionRepository;
    private final LeaderboardRepository leaderboardRepository;
    private final ProblemRepository problemRepository;

    public WebhookService(
            SubmissionRepository submissionRepository,
            LeaderboardRepository leaderboardRepository,
            ProblemRepository problemRepository) {

        this.submissionRepository = submissionRepository;
        this.leaderboardRepository = leaderboardRepository;
        this.problemRepository = problemRepository;
    }

    @Transactional
    public void processSubmit(WebhookRequest request) {

        if (!StringUtils.hasText(request.submissionId())
                || !StringUtils.hasText(request.status())
                || request.score() == null) {

            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    Map.of("error", "submission_id, status and score are required")
            );
        }

        Integer submissionId;

        try {
            submissionId = Integer.valueOf(request.submissionId());
        } catch (NumberFormatException exception) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    Map.of("error", "Invalid submission_id")
            );
        }

        Submission submission = submissionRepository.findById(submissionId)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND,
                        Map.of("error", "Submission not found")
                ));

        // Update submission information
        submission.setScore(request.score());
        submission.setFailedTestCase(request.failedTestCase());
        submission.setResult(request.status());
        submission.setVerdict(request.message());

        submissionRepository.save(submission);

        // Get problem information
        Integer problemId = submission.getProblemId();

        Problem problem = problemRepository.findById(problemId)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND,
                        Map.of("error", "Problem not found")
                ));

        String teamId = submission.getTeamId();
        Integer eventId = submission.getEventId();

        if (!StringUtils.hasText(teamId)) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    Map.of("error", "Submission has no team_id")
            );
        }

        // Find or create leaderboard entry
        Leaderboard leaderboard = leaderboardRepository
                .findByEventIdAndTeamId(eventId, teamId)
                .orElseGet(() -> createLeaderboard(submission, problem));

        // Map problem ID to leaderboard slot 1, 2, 3 or 4
        int slot = problemId % 4;
        if (slot == 0) {
            slot = 4;
        }

        int previousScore = getProblemScore(leaderboard, slot);
        int newScore = request.score();

        // Only update the team's best score for this problem
        if (newScore > previousScore) {
            setProblemScore(leaderboard, slot, newScore);

            leaderboard.setTotalScore(
                    safeValue(leaderboard.getTotalScore())
                            + (newScore - previousScore)
            );

            leaderboard.setLastSubmissionTime(Instant.now());
        }

        // Count every submission, including unsuccessful attempts
        leaderboard.setTotalSubmissions(
                safeValue(leaderboard.getTotalSubmissions()) + 1
        );

        leaderboardRepository.save(leaderboard);
    }

    private Leaderboard createLeaderboard(
            Submission submission, Problem problem) {

        Leaderboard leaderboard = new Leaderboard();

        leaderboard.setTeamId(submission.getTeamId());
        leaderboard.setTeamname(submission.getTeamname());
        leaderboard.setEventId(submission.getEventId());
        leaderboard.setJunior(problem.isJunior());

        leaderboard.setProblem1(0);
        leaderboard.setProblem2(0);
        leaderboard.setProblem3(0);
        leaderboard.setProblem4(0);
        leaderboard.setTotalScore(0);
        leaderboard.setTotalSubmissions(0);
        leaderboard.setLastSubmissionTime(Instant.now());

        return leaderboard;
    }

    private int getProblemScore(Leaderboard leaderboard, int slot) {

        return switch (slot) {
            case 1 -> safeValue(leaderboard.getProblem1());
            case 2 -> safeValue(leaderboard.getProblem2());
            case 3 -> safeValue(leaderboard.getProblem3());
            case 4 -> safeValue(leaderboard.getProblem4());
            default -> 0;
        };
    }

    private void setProblemScore(
            Leaderboard leaderboard, int slot, int score) {

        switch (slot) {
            case 1 -> leaderboard.setProblem1(score);
            case 2 -> leaderboard.setProblem2(score);
            case 3 -> leaderboard.setProblem3(score);
            case 4 -> leaderboard.setProblem4(score);
        }
    }

    private int safeValue(Integer value) {
        return value == null ? 0 : value;
    }
}
