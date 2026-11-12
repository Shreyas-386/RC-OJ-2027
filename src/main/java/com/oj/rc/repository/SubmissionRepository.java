package com.oj.rc.repository;

import com.oj.rc.entity.Submission;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SubmissionRepository extends JpaRepository<Submission, Integer> {

    // Newest submission first, like the Node "gethistory" endpoint
    List<Submission> findByTeamIdOrderBySubmittedAtDesc(String teamId);

    boolean existsByProblemId(Integer problemId);

    long countByProblemIdAndEventId(Integer problemId, Integer eventId);

    long countByProblemIdAndEventIdAndResult(Integer problemId, Integer eventId, String result);

    // Submissions of one team (with the given result) on any of the given problems
    long countByTeamIdAndEventIdAndResultAndProblemIdIn(
            String teamId, Integer eventId, String result, Collection<Integer> problemIds);
}
