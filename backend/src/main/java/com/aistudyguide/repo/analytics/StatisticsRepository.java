package com.aistudyguide.repo.analytics;

import com.aistudyguide.dto.response.Statistics;
import com.aistudyguide.dto.response.SubjectCount;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class StatisticsRepository {

    private final JdbcClient jdbc;

    public StatisticsRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Statistics load(UUID userId, String note) {
        long totalAssignments = count("select count(*) from assignments where user_id = ?", userId);
        long withRoadmap = count("""
                select count(distinct a.id) from assignments a
                join roadmaps r on r.assignment_id = a.id and r.status = 'ACTIVE'
                where a.user_id = ?""", userId);
        long totalSteps = count("""
                select count(s.id) from assignments a
                join roadmaps r on r.assignment_id = a.id and r.status = 'ACTIVE'
                join roadmap_steps s on s.roadmap_id = r.id
                where a.user_id = ?""", userId);
        long completed = count(
                "select count(*) from step_progress where user_id = ? and status = 'COMPLETED_BY_STUDENT'", userId);
        long hints = count("select coalesce(sum(hints_requested), 0) from step_progress where user_id = ?", userId);
        long activeDays = count("""
                select count(distinct (updated_at at time zone 'Asia/Ho_Chi_Minh')::date) from assignments
                where user_id = ? and updated_at > now() - interval '30 days'""", userId);

        List<SubjectCount> bySubject = jdbc.sql("""
                        select coalesce(subject, 'Chưa rõ') as subject, count(*) as assignments
                        from assignments where user_id = ?
                        group by coalesce(subject, 'Chưa rõ') order by count(*) desc, 1""")
                .param(userId)
                .query((rs, i) -> new SubjectCount(rs.getString("subject"), rs.getLong("assignments")))
                .list();

        return new Statistics(totalAssignments, withRoadmap, totalSteps, completed, hints, activeDays, bySubject,
                note);
    }

    private long count(String sql, UUID userId) {
        Long value = jdbc.sql(sql).param(userId).query(Long.class).single();
        return value == null ? 0 : value;
    }
}
