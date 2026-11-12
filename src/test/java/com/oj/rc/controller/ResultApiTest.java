package com.oj.rc.controller;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.oj.rc.entity.Event;
import com.oj.rc.entity.Problem;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ResultApiTest extends ApiTestBase {

    private final Instant now = Instant.now();

    // ---------- ranking ----------

    @Test
    void rank_isOrderedByScore_thenByEarlierLastSubmission() throws Exception {
        Event contest = saveRunningEvent();
        saveLeaderboardEntry(contest.getId(), "low", false, 100, 3, now.minus(Duration.ofMinutes(50)));
        saveLeaderboardEntry(contest.getId(), "high-late", false, 300, 5, now.minus(Duration.ofMinutes(10)));
        saveLeaderboardEntry(contest.getId(), "high-early", false, 300, 6, now.minus(Duration.ofMinutes(40)));

        getWithToken("/result", userToken("high-early", contest, false))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rank").value(1));
        getWithToken("/result", userToken("high-late", contest, false))
                .andExpect(jsonPath("$.rank").value(2));
        getWithToken("/result", userToken("low", contest, false))
                .andExpect(jsonPath("$.rank").value(3));
    }

    @Test
    void rank_ofATeamWithTheSameScoreAndTime_isStillADifferentNumber() throws Exception {
        Event contest = saveRunningEvent();
        Instant sameTime = now.minus(Duration.ofMinutes(5));
        saveLeaderboardEntry(contest.getId(), "first-in-table", false, 100, 1, sameTime);
        saveLeaderboardEntry(contest.getId(), "second-in-table", false, 100, 1, sameTime);

        getWithToken("/result", userToken("first-in-table", contest, false)).andExpect(jsonPath("$.rank").value(1));
        getWithToken("/result", userToken("second-in-table", contest, false)).andExpect(jsonPath("$.rank").value(2));
    }

    @Test
    void rank_putsATeamWithoutALastSubmissionTimeAfterTeamsWithOneWhenScoresAreEqual() throws Exception {
        Event contest = saveRunningEvent();
        saveLeaderboardEntry(contest.getId(), "never-submitted", false, 0, 0, null);
        saveLeaderboardEntry(contest.getId(), "submitted", false, 0, 2, now);

        getWithToken("/result", userToken("submitted", contest, false)).andExpect(jsonPath("$.rank").value(1));
        getWithToken("/result", userToken("never-submitted", contest, false)).andExpect(jsonPath("$.rank").value(2));
    }

    @Test
    void rank_ignoresOtherEventsAndTheOtherGroup() throws Exception {
        Event contest = saveRunningEvent();
        Event otherContest = saveEvent("Other contest", null, null);
        saveLeaderboardEntry(contest.getId(), "me", false, 50, 2, now);
        saveLeaderboardEntry(otherContest.getId(), "strong-in-other-event", false, 900, 2, now);
        saveLeaderboardEntry(contest.getId(), "strong-junior", true, 900, 2, now);

        getWithToken("/result", userToken("me", contest, false))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rank").value(1));
    }

    // ---------- the returned numbers ----------

    @Test
    void result_containsTheTeamsScoreAndStatistics() throws Exception {
        Event contest = saveRunningEvent();
        Problem first = saveProblem(contest.getId(), "First", false);
        Problem second = saveProblem(contest.getId(), "Second", false);
        saveLeaderboardEntry(contest.getId(), "me", false, 250, 4, now);
        saveJudgedSubmission("me", contest.getId(), first.getId(), "accepted");
        saveJudgedSubmission("me", contest.getId(), second.getId(), "accepted");
        saveJudgedSubmission("me", contest.getId(), second.getId(), "wrong");
        saveJudgedSubmission("me", contest.getId(), second.getId(), "timeout");

        getWithToken("/result", userToken("me", contest, false))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.teamname").value("Team me"))
                .andExpect(jsonPath("$.isjunior").value(false))
                .andExpect(jsonPath("$.rank").value(1))
                .andExpect(jsonPath("$.total_score").value(250))
                .andExpect(jsonPath("$.total_submissions").value(4))
                // text, like the Node API (SQL COUNT through the PostgreSQL driver)
                .andExpect(jsonPath("$.problems_solved").value("2"))
                .andExpect(jsonPath("$.accuracy").value("50.00%"));
    }

    @Test
    void problemsSolved_countsAcceptedSubmissions_soTwoAcceptedAnswersToOneProblemCountTwice() throws Exception {
        // Same behaviour as the SQL in the Node app (COUNT(s.problem_id) over the joined rows)
        Event contest = saveRunningEvent();
        Problem problem = saveProblem(contest.getId(), "First", false);
        saveLeaderboardEntry(contest.getId(), "me", false, 100, 4, now);
        saveJudgedSubmission("me", contest.getId(), problem.getId(), "accepted");
        saveJudgedSubmission("me", contest.getId(), problem.getId(), "accepted");

        getWithToken("/result", userToken("me", contest, false))
                .andExpect(jsonPath("$.problems_solved").value("2"))
                .andExpect(jsonPath("$.accuracy").value("50.00%"));
    }

    @Test
    void problemsSolved_ignoresOtherTeamsOtherEventsAndOtherGroups() throws Exception {
        Event contest = saveRunningEvent();
        Event otherContest = saveEvent("Other contest", null, null);
        Problem seniorProblem = saveProblem(contest.getId(), "Senior", false);
        Problem juniorProblem = saveProblem(contest.getId(), "Junior", true);
        Problem otherEventProblem = saveProblem(otherContest.getId(), "Other event", false);
        saveLeaderboardEntry(contest.getId(), "me", false, 100, 10, now);
        saveJudgedSubmission("me", contest.getId(), seniorProblem.getId(), "accepted");     // counted
        saveJudgedSubmission("someone-else", contest.getId(), seniorProblem.getId(), "accepted");
        saveJudgedSubmission("me", contest.getId(), juniorProblem.getId(), "accepted");
        saveJudgedSubmission("me", otherContest.getId(), otherEventProblem.getId(), "accepted");
        saveJudgedSubmission("me", contest.getId(), seniorProblem.getId(), "Pending");

        getWithToken("/result", userToken("me", contest, false))
                .andExpect(jsonPath("$.problems_solved").value("1"))
                .andExpect(jsonPath("$.accuracy").value("10.00%"));
    }

    @Test
    void accuracy_isZeroWhenTheTeamHasNoSubmissions() throws Exception {
        Event contest = saveRunningEvent();
        saveProblem(contest.getId(), "First", false);
        saveLeaderboardEntry(contest.getId(), "me", false, 0, 0, null);

        getWithToken("/result", userToken("me", contest, false))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.problems_solved").value("0"))
                .andExpect(jsonPath("$.accuracy").value("0.00%"));
    }

    @Test
    void accuracy_isRoundedToTwoDecimals() throws Exception {
        Event contest = saveRunningEvent();
        Problem problem = saveProblem(contest.getId(), "First", false);
        saveLeaderboardEntry(contest.getId(), "me", false, 100, 3, now);
        saveJudgedSubmission("me", contest.getId(), problem.getId(), "accepted");

        getWithToken("/result", userToken("me", contest, false))
                .andExpect(jsonPath("$.accuracy").value("33.33%"));
    }

    @Test
    void result_forAJuniorTeam_usesTheJuniorLeaderboard() throws Exception {
        Event contest = saveRunningEvent();
        saveLeaderboardEntry(contest.getId(), "junior-team", true, 70, 2, now);

        getWithToken("/result", userToken("junior-team", contest, true))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isjunior").value(true))
                .andExpect(jsonPath("$.total_score").value(70));
    }

    @Test
    void result_worksWithTheTrailingSlashToo() throws Exception {
        Event contest = saveRunningEvent();
        saveLeaderboardEntry(contest.getId(), "me", false, 10, 1, now);

        getWithToken("/result/", userToken("me", contest, false)).andExpect(status().isOk());
    }

    // ---------- missing data ----------

    @Test
    void result_withNoLeaderboardForTheEvent_returns404() throws Exception {
        Event contest = saveRunningEvent();

        getWithToken("/result", userToken("me", contest, false))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("No leaderboard data for this event."));
    }

    @Test
    void result_forATeamThatIsNotOnTheLeaderboard_returns404() throws Exception {
        Event contest = saveRunningEvent();
        saveLeaderboardEntry(contest.getId(), "someone-else", false, 100, 1, now);

        getWithToken("/result", userToken("me", contest, false))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Team not found in this event."));
    }

    @Test
    void result_forATeamThatIsOnlyOnTheOtherGroupsLeaderboard_returns404() throws Exception {
        Event contest = saveRunningEvent();
        saveLeaderboardEntry(contest.getId(), "me", true, 100, 1, now);

        getWithToken("/result", userToken("me", contest, false))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("No leaderboard data for this event."));
    }

    // ---------- tokens ----------

    @Test
    void result_withAnAdminToken_returns400_becauseThereIsNoTeamInIt() throws Exception {
        getWithToken("/result", adminToken())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Missing event_id or team_id in user data."));
    }

    @Test
    void result_withoutToken_returns403() throws Exception {
        getWithToken("/result", null)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("Access denied"));
    }

    @Test
    void result_withGarbageToken_returns403() throws Exception {
        getWithToken("/result", "not.a.jwt")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("Invalid token. Please log in again."));
    }

    @Test
    void result_withExpiredToken_returns401() throws Exception {
        String expired = jwtService.createToken(
                Map.of("id", 1, "event_id", 1, "isjunior", false, "team_id", "me"), Duration.ofMinutes(-5));

        getWithToken("/result", expired)
                .andExpect(status().isUnauthorized());
    }

    @Test
    void result_cannotBeAskedForAnotherTeam_theTeamComesFromTheToken() throws Exception {
        Event contest = saveRunningEvent();
        saveLeaderboardEntry(contest.getId(), "team-a", false, 500, 5, now);
        saveLeaderboardEntry(contest.getId(), "team-b", false, 10, 1, now);

        // Query parameters are ignored: team-b's token always gives team-b's result
        getWithToken("/result?team_id=team-a&event_id=999", userToken("team-b", contest, false))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.teamname").value("Team team-b"))
                .andExpect(jsonPath("$.total_score").value(10))
                .andExpect(jsonPath("$.rank").value(2));
    }
}
