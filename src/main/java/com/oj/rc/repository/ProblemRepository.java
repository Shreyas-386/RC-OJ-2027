package com.oj.rc.repository;

import com.oj.rc.entity.Problem;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProblemRepository extends JpaRepository<Problem, Integer> {

    // The problems of one event, for either the junior or the senior group
    List<Problem> findByEventIdAndJuniorOrderByIdAsc(Integer eventId, boolean junior);
}
