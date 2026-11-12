package com.oj.rc.repository;

import com.oj.rc.entity.ProblemSample;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProblemSampleRepository extends JpaRepository<ProblemSample, Integer> {

    List<ProblemSample> findByProblemIdOrderByIdAsc(Integer problemId);

    // One query for the samples of many problems (used by the problem list)
    List<ProblemSample> findByProblemIdInOrderByIdAsc(Collection<Integer> problemIds);

    boolean existsByProblemId(Integer problemId);

    void deleteByProblemId(Integer problemId);
}
