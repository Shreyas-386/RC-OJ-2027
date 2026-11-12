package com.oj.rc.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.oj.rc.entity.Event;
import com.oj.rc.entity.Problem;
import com.oj.rc.entity.ProblemSample;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;

class ProblemApiTest extends ApiTestBase {

    private static final String NEW_PROBLEM = "{\"title\":\"Sum\",\"description\":\"Add two numbers\",\"event_id\":%d}";

    // ---------- GET /problems (list for the logged-in team) ----------

    @Test
    void list_returnsOnlyProblemsOfTheTokensEventAndGroup_withTheirSamples() throws Exception {
        Event contest = saveRunningEvent();
        Event otherContest = saveEvent("Other contest", null, null);
        Problem seniorProblem = saveProblem(contest.getId(), "Senior problem", false);
        saveProblem(contest.getId(), "Junior problem", true);
        saveProblem(otherContest.getId(), "Problem of another event", false);
        saveSample(seniorProblem.getId(), "2", "4");
        saveSample(seniorProblem.getId(), "3", "9");

        getWithToken("/problems", userToken("team-1", contest, false))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].title").value("Senior problem"))
                .andExpect(jsonPath("$[0].description").value("Description of Senior problem"))
                .andExpect(jsonPath("$[0].isjunior").value(false))
                .andExpect(jsonPath("$[0].event_id").value(contest.getId()))
                .andExpect(jsonPath("$[0].score").value(50))
                .andExpect(jsonPath("$[0].time_limit").value(2))
                .andExpect(jsonPath("$[0].memory_limit").value(256))
                .andExpect(jsonPath("$[0].samples.length()").value(2))
                .andExpect(jsonPath("$[0].samples[0].input").value("2"))
                .andExpect(jsonPath("$[0].samples[0].output").value("4"))
                .andExpect(jsonPath("$[0].samples[0].problem_id").value(seniorProblem.getId()))
                .andExpect(jsonPath("$[1]").doesNotExist());
    }

    @Test
    void list_forJuniorTeams_returnsTheJuniorProblems() throws Exception {
        Event contest = saveRunningEvent();
        saveProblem(contest.getId(), "Senior problem", false);
        saveProblem(contest.getId(), "Junior problem", true);

        getWithToken("/problems", userToken("team-1", contest, true))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].title").value("Junior problem"));
    }

    @Test
    void list_worksWithTheTrailingSlashToo() throws Exception {
        Event contest = saveRunningEvent();

        getWithToken("/problems/", userToken("team-1", contest, false))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void list_withAnAdminToken_returns500_becauseThereIsNoEventInIt() throws Exception {
        // Same as Node: only user tokens contain event_id and isjunior
        getWithToken("/problems", adminToken())
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error").value("Failed to fetch problems"));
    }

    @Test
    void list_withoutToken_returns403() throws Exception {
        getWithToken("/problems", null)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("Access denied"));
    }

    @Test
    void list_withExpiredToken_returns401() throws Exception {
        String expired = jwtService.createToken(Map.of("id", 1, "event_id", 1, "isjunior", false), Duration.ofMinutes(-5));

        getWithToken("/problems", expired)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Token expired. Please log in again."));
    }

    // ---------- GET /problems/{id} ----------

    @Test
    void getOne_returnsTheProblemWithItsSamples() throws Exception {
        Event contest = saveRunningEvent();
        Problem problem = saveProblem(contest.getId(), "Sum", false);
        saveSample(problem.getId(), "1 2", "3");

        getWithToken("/problems/" + problem.getId(), userToken("team-1", contest, false))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(problem.getId()))
                .andExpect(jsonPath("$.title").value("Sum"))
                .andExpect(jsonPath("$.samples.length()").value(1))
                .andExpect(jsonPath("$.samples[0].output").value("3"));
    }

    @Test
    void getOne_forAMissingProblem_returns404() throws Exception {
        getWithToken("/problems/424242", userToken("team-1", saveRunningEvent(), false))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Problem not found"));
    }

    @Test
    void getOne_withANonNumericId_returns400() throws Exception {
        getWithToken("/problems/abc", userToken("team-1", saveRunningEvent(), false))
                .andExpect(status().isBadRequest());
    }

    @Test
    void getOne_withoutToken_returns403() throws Exception {
        getWithToken("/problems/1", null).andExpect(status().isForbidden());
    }

    // ---------- GET /problems/accuracy ----------

    @Test
    void accuracy_countsAcceptedAndTotalSubmissionsPerProblem() throws Exception {
        Event contest = saveRunningEvent();
        Event otherContest = saveEvent("Other contest", null, null);
        Problem first = saveProblem(contest.getId(), "First", false);
        Problem second = saveProblem(contest.getId(), "Second", false);
        Problem allCorrect = saveProblem(contest.getId(), "All correct", false);
        saveProblem(contest.getId(), "Junior problem", true); // other group, must not be listed

        saveJudgedSubmission("team-1", contest.getId(), first.getId(), "accepted");
        saveJudgedSubmission("team-2", contest.getId(), first.getId(), "wrong");
        saveJudgedSubmission("team-3", contest.getId(), first.getId(), "timeout");
        saveJudgedSubmission("team-1", otherContest.getId(), first.getId(), "accepted"); // other event, not counted
        saveJudgedSubmission("team-1", contest.getId(), allCorrect.getId(), "accepted");

        getWithToken("/problems/accuracy", userToken("team-1", contest, false))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                // counts are text, like the Node API
                .andExpect(jsonPath("$[0].problem_id").value(first.getId()))
                .andExpect(jsonPath("$[0].total_submissions").value("3"))
                .andExpect(jsonPath("$[0].accepted_submissions").value("1"))
                .andExpect(jsonPath("$[0].accuracy").value("33.33%"))
                .andExpect(jsonPath("$[1].problem_id").value(second.getId()))
                .andExpect(jsonPath("$[1].total_submissions").value("0"))
                .andExpect(jsonPath("$[1].accepted_submissions").value("0"))
                .andExpect(jsonPath("$[1].accuracy").value("0.00%"))
                .andExpect(jsonPath("$[2].accuracy").value("100.00%"));
    }

    @Test
    void accuracy_roundsToTwoDecimals() throws Exception {
        Event contest = saveRunningEvent();
        Problem problem = saveProblem(contest.getId(), "First", false);
        saveJudgedSubmission("a", contest.getId(), problem.getId(), "accepted");
        saveJudgedSubmission("b", contest.getId(), problem.getId(), "accepted");
        saveJudgedSubmission("c", contest.getId(), problem.getId(), "wrong");

        getWithToken("/problems/accuracy", userToken("a", contest, false))
                .andExpect(jsonPath("$[0].accuracy").value("66.67%"));
    }

    @Test
    void accuracy_isNotTreatedAsAProblemId() throws Exception {
        getWithToken("/problems/accuracy", userToken("team-1", saveRunningEvent(), false))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void accuracy_withAnAdminToken_returns500() throws Exception {
        getWithToken("/problems/accuracy", adminToken())
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error").value("Internal server error"));
    }

    // ---------- POST /problems/create ----------

    @Test
    void create_savesTheProblemWithItsSamples_andUsesDefaults() throws Exception {
        Event contest = saveRunningEvent();
        String body = "{\"title\":\"Sum\",\"description\":\"Add two numbers\",\"event_id\":" + contest.getId()
                + ",\"input_format\":\"Two integers\",\"samples\":["
                + "{\"input\":\"1 2\",\"output\":\"3\",\"explanation\":\"1+2\"},"
                + "{\"input\":\"2 2\",\"output\":\"4\"}]}";

        postJson("/problems/create", body, adminToken())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.message").value("Problem created"))
                .andExpect(jsonPath("$.problem.id").isNumber())
                .andExpect(jsonPath("$.problem.title").value("Sum"))
                .andExpect(jsonPath("$.problem.input_format").value("Two integers"))
                .andExpect(jsonPath("$.problem.score").value(50))
                .andExpect(jsonPath("$.problem.isjunior").value(false))
                .andExpect(jsonPath("$.problem.time_limit").value(2))
                .andExpect(jsonPath("$.problem.memory_limit").value(256))
                .andExpect(jsonPath("$.problem.event_id").value(contest.getId()))
                .andExpect(jsonPath("$.problem.samples").doesNotExist());

        Problem saved = problemRepository.findAll().get(0);
        assertThat(sampleRepository.findByProblemIdOrderByIdAsc(saved.getId()))
                .extracting(ProblemSample::getOutput, ProblemSample::getExplanation)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("3", "1+2"), org.assertj.core.groups.Tuple.tuple("4", null));
    }

    @Test
    void create_acceptsAllOptionalFields() throws Exception {
        Event contest = saveRunningEvent();
        String body = "{\"title\":\"Hard\",\"description\":\"d\",\"event_id\":" + contest.getId()
                + ",\"score\":200,\"isjunior\":true,\"time_limit\":5,\"memory_limit\":512}";

        postJson("/problems/create", body, adminToken())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.problem.score").value(200))
                .andExpect(jsonPath("$.problem.isjunior").value(true))
                .andExpect(jsonPath("$.problem.time_limit").value(5))
                .andExpect(jsonPath("$.problem.memory_limit").value(512));
    }

    @Test
    void create_asANormalUser_returns403_andSavesNothing() throws Exception {
        Event contest = saveRunningEvent();

        postJson("/problems/create", String.format(NEW_PROBLEM, contest.getId()), userToken("team-1", contest, false))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("Access only For Admins"));

        assertThat(problemRepository.count()).isZero();
    }

    @Test
    void create_withoutToken_returns403() throws Exception {
        postJson("/problems/create", String.format(NEW_PROBLEM, 1))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("Access denied"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"description\":\"d\",\"event_id\":1}",
            "{\"title\":\"t\",\"event_id\":1}",
            "{\"title\":\"t\",\"description\":\"d\"}",
            "{\"title\":\"\",\"description\":\"d\",\"event_id\":1}"})
    void create_withAMissingRequiredField_returns400(String body) throws Exception {
        postJson("/problems/create", body, adminToken())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Missing required fields"));

        assertThat(problemRepository.count()).isZero();
    }

    @Test
    void create_forAnUnknownEvent_returns400() throws Exception {
        postJson("/problems/create", String.format(NEW_PROBLEM, 999999), adminToken())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Event not found"));
    }

    @Test
    void create_withASampleWithoutOutput_returns400_andSavesNothing() throws Exception {
        Event contest = saveRunningEvent();
        String body = "{\"title\":\"Sum\",\"description\":\"d\",\"event_id\":" + contest.getId()
                + ",\"samples\":[{\"input\":\"1 2\",\"output\":\"3\"},{\"input\":\"2 2\"}]}";

        postJson("/problems/create", body, adminToken())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Each sample needs an input and an output"));

        assertThat(problemRepository.count()).isZero();
        assertThat(sampleRepository.count()).isZero();
    }

    // ---------- PUT /problems/{id} ----------

    @Test
    void update_changesOnlyTheSentFields() throws Exception {
        Event contest = saveRunningEvent();
        Problem problem = saveProblem(contest.getId(), "Old title", false);

        // score 0 and the empty description are ignored, like the "||" rule in Node
        sendJson(HttpMethod.PUT, "/problems/" + problem.getId(),
                "{\"title\":\"New title\",\"score\":0,\"description\":\"\",\"isjunior\":true,\"time_limit\":9}", adminToken())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Problem updated successfully"))
                .andExpect(jsonPath("$.problem.title").value("New title"))
                .andExpect(jsonPath("$.problem.isjunior").value(true));

        Problem saved = problemRepository.findById(problem.getId()).orElseThrow();
        assertThat(saved.getTitle()).isEqualTo("New title");
        assertThat(saved.getDescription()).isEqualTo("Description of Old title");
        assertThat(saved.getScore()).isEqualTo(50);
        assertThat(saved.isJunior()).isTrue();
        assertThat(saved.getTimeLimit()).isEqualTo(9);
        assertThat(saved.getMemoryLimit()).isEqualTo(256);
        assertThat(saved.getEventId()).isEqualTo(contest.getId());
    }

    @Test
    void update_canSetIsjuniorBackToFalse() throws Exception {
        Event contest = saveRunningEvent();
        Problem problem = saveProblem(contest.getId(), "Junior problem", true);

        sendJson(HttpMethod.PUT, "/problems/" + problem.getId(), "{\"isjunior\":false}", adminToken())
                .andExpect(status().isOk());

        assertThat(problemRepository.findById(problem.getId()).orElseThrow().isJunior()).isFalse();
    }

    @Test
    void update_withSamples_replacesAllOldSamples() throws Exception {
        Event contest = saveRunningEvent();
        Problem problem = saveProblem(contest.getId(), "Sum", false);
        saveSample(problem.getId(), "old 1", "old 1");
        saveSample(problem.getId(), "old 2", "old 2");

        sendJson(HttpMethod.PUT, "/problems/" + problem.getId(),
                "{\"samples\":[{\"input\":\"new\",\"output\":\"NEW\"}]}", adminToken())
                .andExpect(status().isOk());

        assertThat(sampleRepository.findByProblemIdOrderByIdAsc(problem.getId()))
                .extracting(ProblemSample::getInput)
                .containsExactly("new");
    }

    @Test
    void update_withoutSamples_keepsTheOldSamples() throws Exception {
        Event contest = saveRunningEvent();
        Problem problem = saveProblem(contest.getId(), "Sum", false);
        saveSample(problem.getId(), "keep", "me");

        sendJson(HttpMethod.PUT, "/problems/" + problem.getId(), "{\"title\":\"Renamed\"}", adminToken())
                .andExpect(status().isOk());

        assertThat(sampleRepository.findByProblemIdOrderByIdAsc(problem.getId())).hasSize(1);
    }

    @Test
    void update_withAnInvalidSample_changesNothing() throws Exception {
        Event contest = saveRunningEvent();
        Problem problem = saveProblem(contest.getId(), "Sum", false);
        saveSample(problem.getId(), "keep", "me");

        sendJson(HttpMethod.PUT, "/problems/" + problem.getId(),
                "{\"title\":\"Renamed\",\"samples\":[{\"input\":\"no output\"}]}", adminToken())
                .andExpect(status().isBadRequest());

        assertThat(problemRepository.findById(problem.getId()).orElseThrow().getTitle()).isEqualTo("Sum");
        assertThat(sampleRepository.findByProblemIdOrderByIdAsc(problem.getId())).hasSize(1);
    }

    @Test
    void update_forAMissingProblem_returns404() throws Exception {
        sendJson(HttpMethod.PUT, "/problems/424242", "{\"title\":\"x\"}", adminToken())
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Problem with ID 424242 not found"));
    }

    @Test
    void update_toAnUnknownEvent_returns400() throws Exception {
        Problem problem = saveProblem(saveRunningEvent().getId(), "Sum", false);

        sendJson(HttpMethod.PUT, "/problems/" + problem.getId(), "{\"event_id\":999999}", adminToken())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Event not found"));
    }

    @Test
    void update_asANormalUser_returns403_andChangesNothing() throws Exception {
        Event contest = saveRunningEvent();
        Problem problem = saveProblem(contest.getId(), "Sum", false);

        sendJson(HttpMethod.PUT, "/problems/" + problem.getId(), "{\"title\":\"Hacked\"}", userToken("team-1", contest, false))
                .andExpect(status().isForbidden());

        assertThat(problemRepository.findById(problem.getId()).orElseThrow().getTitle()).isEqualTo("Sum");
    }

    // ---------- POST /problems/{id}/samples ----------

    @Test
    void addSample_savesItForTheProblem() throws Exception {
        Problem problem = saveProblem(saveRunningEvent().getId(), "Sum", false);

        postJson("/problems/" + problem.getId() + "/samples",
                "{\"input\":\"5\",\"output\":\"25\",\"explanation\":\"5*5\"}", adminToken())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.message").value("Sample added"))
                .andExpect(jsonPath("$.sample.id").isNumber())
                .andExpect(jsonPath("$.sample.problem_id").value(problem.getId()))
                .andExpect(jsonPath("$.sample.input").value("5"))
                .andExpect(jsonPath("$.sample.output").value("25"))
                .andExpect(jsonPath("$.sample.explanation").value("5*5"));

        assertThat(sampleRepository.findByProblemIdOrderByIdAsc(problem.getId())).hasSize(1);
    }

    @Test
    void addSample_toAMissingProblem_returns404() throws Exception {
        postJson("/problems/424242/samples", "{\"input\":\"5\",\"output\":\"25\"}", adminToken())
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Problem not found"));
    }

    @Test
    void addSample_withoutOutput_returns400() throws Exception {
        Problem problem = saveProblem(saveRunningEvent().getId(), "Sum", false);

        postJson("/problems/" + problem.getId() + "/samples", "{\"input\":\"5\"}", adminToken())
                .andExpect(status().isBadRequest());

        assertThat(sampleRepository.count()).isZero();
    }

    @Test
    void addSample_asANormalUser_returns403() throws Exception {
        Event contest = saveRunningEvent();
        Problem problem = saveProblem(contest.getId(), "Sum", false);

        postJson("/problems/" + problem.getId() + "/samples", "{\"input\":\"5\",\"output\":\"25\"}",
                userToken("team-1", contest, false))
                .andExpect(status().isForbidden());

        assertThat(sampleRepository.count()).isZero();
    }

    // ---------- PUT /problems/{sampleId}/samples ----------

    @Test
    void updateSample_changesOnlyTheSentFields_andTheUrlHoldsTheSampleId() throws Exception {
        Problem problem = saveProblem(saveRunningEvent().getId(), "Sum", false);
        ProblemSample sample = saveSample(problem.getId(), "old input", "old output");

        sendJson(HttpMethod.PUT, "/problems/" + sample.getId() + "/samples",
                "{\"output\":\"new output\",\"explanation\":\"now explained\"}", adminToken())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Sample updated successfully"))
                .andExpect(jsonPath("$.sample.id").value(sample.getId()))
                .andExpect(jsonPath("$.sample.input").value("old input"))
                .andExpect(jsonPath("$.sample.output").value("new output"))
                .andExpect(jsonPath("$.sample.explanation").value("now explained"));
    }

    @Test
    void updateSample_forAMissingSample_returns404() throws Exception {
        sendJson(HttpMethod.PUT, "/problems/424242/samples", "{\"output\":\"x\"}", adminToken())
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Sample with ID 424242 not found"));
    }

    @Test
    void updateSample_asANormalUser_returns403() throws Exception {
        Event contest = saveRunningEvent();
        Problem problem = saveProblem(contest.getId(), "Sum", false);
        ProblemSample sample = saveSample(problem.getId(), "in", "out");

        sendJson(HttpMethod.PUT, "/problems/" + sample.getId() + "/samples", "{\"output\":\"hacked\"}",
                userToken("team-1", contest, false))
                .andExpect(status().isForbidden());

        assertThat(sampleRepository.findById(sample.getId()).orElseThrow().getOutput()).isEqualTo("out");
    }

    // ---------- DELETE /problems/{id} ----------

    @Test
    void delete_removesAProblemWithoutSamplesAndSubmissions() throws Exception {
        Problem problem = saveProblem(saveRunningEvent().getId(), "Sum", false);

        sendJson(HttpMethod.DELETE, "/problems/" + problem.getId(), null, adminToken())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Problem deleted"));

        assertThat(problemRepository.existsById(problem.getId())).isFalse();
    }

    @Test
    void delete_forAMissingProblem_returns404() throws Exception {
        sendJson(HttpMethod.DELETE, "/problems/424242", null, adminToken())
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Problem not found"));
    }

    @Test
    void delete_ofAProblemWithSamples_returns409_andKeepsEverything() throws Exception {
        Problem problem = saveProblem(saveRunningEvent().getId(), "Sum", false);
        saveSample(problem.getId(), "in", "out");

        sendJson(HttpMethod.DELETE, "/problems/" + problem.getId(), null, adminToken())
                .andExpect(status().isConflict());

        assertThat(problemRepository.existsById(problem.getId())).isTrue();
        assertThat(sampleRepository.count()).isEqualTo(1);
    }

    @Test
    void delete_ofAProblemWithSubmissions_returns409() throws Exception {
        Event contest = saveRunningEvent();
        Problem problem = saveProblem(contest.getId(), "Sum", false);
        saveJudgedSubmission("team-1", contest.getId(), problem.getId(), "accepted");

        sendJson(HttpMethod.DELETE, "/problems/" + problem.getId(), null, adminToken())
                .andExpect(status().isConflict());

        assertThat(problemRepository.existsById(problem.getId())).isTrue();
        assertThat(submissionRepository.count()).isEqualTo(1);
    }

    @Test
    void delete_asANormalUser_returns403_andKeepsTheProblem() throws Exception {
        Event contest = saveRunningEvent();
        Problem problem = saveProblem(contest.getId(), "Sum", false);

        sendJson(HttpMethod.DELETE, "/problems/" + problem.getId(), null, userToken("team-1", contest, false))
                .andExpect(status().isForbidden());

        assertThat(problemRepository.existsById(problem.getId())).isTrue();
    }

    @Test
    void delete_withoutToken_returns403() throws Exception {
        sendJson(HttpMethod.DELETE, "/problems/1", null, null).andExpect(status().isForbidden());
    }
}
