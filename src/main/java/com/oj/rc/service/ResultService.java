package com.oj.rc.service;

import com.oj.rc.dto.ResultResponse;
import com.oj.rc.entity.Leaderboard;
import com.oj.rc.entity.Problem;
import com.oj.rc.exception.ApiException;
import com.oj.rc.repository.LeaderboardRepository;
import com.oj.rc.repository.ProblemRepository;
import com.oj.rc.repository.SubmissionRepository;
import com.oj.rc.security.JwtUser;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/**
 * Business logic behind GET /result (resultcontroller.js in the Node app).
 * The leaderboard rows themselves are written by the Node webhook after the Flask worker has judged
 * a submission. This service only reads them, nothing here runs submitted code.
 */
@Service
public class ResultService {

    private static final String ACCEPTED = "accepted";

    // Highest score first. Teams with the same score: the one whose last score change was earlier ranks higher.
    // The null rules are the PostgreSQL defaults, so the order is the same on MySQL.
    // The final "id" only makes the order stable when two teams tie on everything (Node left that to the database).
    private static final Sort RANKING_ORDER = Sort.by(
            Sort.Order.desc("totalScore").nullsFirst(),
            Sort.Order.asc("lastSubmissionTime").nullsLast(),
            Sort.Order.asc("id"));

    private final LeaderboardRepository leaderboardRepository;
    private final ProblemRepository problemRepository;
    private final SubmissionRepository submissionRepository;

    public ResultService(LeaderboardRepository leaderboardRepository,
                         ProblemRepository problemRepository,
                         SubmissionRepository submissionRepository) {
        this.leaderboardRepository = leaderboardRepository;
        this.problemRepository = problemRepository;
        this.submissionRepository = submissionRepository;
    }

    /** The result of the logged-in team. Event, group and team all come from the token, never from the request. */
    public ResultResponse getTeamResult(JwtUser user) {
        Integer eventId = user.eventId();
        String teamId = user.teamId();
        Boolean junior = user.junior();
        if (eventId == null || !StringUtils.hasText(teamId) || junior == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    Map.of("message", "Missing event_id or team_id in user data."));
        }

        List<Leaderboard> leaderboard = leaderboardRepository.findByEventIdAndJunior(eventId, junior, RANKING_ORDER);
        if (leaderboard.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, Map.of("message", "No leaderboard data for this event."));
        }

        int index = positionOfTeam(leaderboard, teamId);
        if (index < 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, Map.of("message", "Team not found in this event."));
        }
        Leaderboard entry = leaderboard.get(index);

        long solved = countAcceptedSubmissions(teamId, eventId, junior);
        return new ResultResponse(
                entry.getTeamname(),
                entry.isJunior(),
                index + 1, // rank starts at 1, teams with the same score and time still get different ranks (as in Node)
                entry.getTotalScore(),
                entry.getTotalSubmissions(),
                String.valueOf(solved),
                accuracyText(solved, entry.getTotalSubmissions()));
    }

    private int positionOfTeam(List<Leaderboard> leaderboard, String teamId) {
        for (int i = 0; i < leaderboard.size(); i++) {
            if (teamId.equals(leaderboard.get(i).getTeamId())) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Same number as the SQL in Node: accepted submissions of this team on the problems of the event and group.
     * Careful: it counts submissions, not different problems, so two accepted answers to the same problem count twice.
     */
    private long countAcceptedSubmissions(String teamId, Integer eventId, boolean junior) {
        List<Integer> problemIds = problemRepository.findByEventIdAndJuniorOrderByIdAsc(eventId, junior).stream()
                .map(Problem::getId)
                .toList();
        if (problemIds.isEmpty()) {
            return 0;
        }
        return submissionRepository.countByTeamIdAndEventIdAndResultAndProblemIdIn(teamId, eventId, ACCEPTED, problemIds);
    }

    // (solved / total submissions) * 100 with two decimals, like JavaScript's toFixed(2)
    private String accuracyText(long solved, Integer totalSubmissions) {
        if (totalSubmissions == null || totalSubmissions <= 0) {
            return "0.00%";
        }
        double accuracy = (double) solved / totalSubmissions * 100;
        return new BigDecimal(accuracy).setScale(2, RoundingMode.HALF_UP).toPlainString() + "%";
    }
}
