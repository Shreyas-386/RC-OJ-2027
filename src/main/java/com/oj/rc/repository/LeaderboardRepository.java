package com.oj.rc.repository;

import com.oj.rc.entity.Leaderboard;
import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface LeaderboardRepository extends JpaRepository<Leaderboard, Integer> {

    // The caller passes the ranking order, see ResultService
    List<Leaderboard> findByEventIdAndJunior(Integer eventId, boolean junior, Sort sort);

    Optional<Leaderboard> findByEventIdAndTeamId(
        Integer eventId, String teamId);
}
