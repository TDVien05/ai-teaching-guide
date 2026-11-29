package com.aistudyguide.repo.assignment;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Assignment summary info for displaying search results, always filtered by userId. */
@Repository
public class AssignmentMetaRepository {

    private final JdbcClient jdbc;

    public AssignmentMetaRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public record AssignmentMeta(String title, String subject, Integer grade, String status, Instant updatedAt) {
    }

    public Map<UUID, AssignmentMeta> loadMeta(UUID userId, List<UUID> ids) {
        Map<UUID, AssignmentMeta> out = new LinkedHashMap<>();
        if (ids.isEmpty()) {
            return out;
        }
        jdbc.sql("select id, title, subject, grade, status, updated_at from assignments where user_id = :userId and id in (:ids)")
                .param("userId", userId)
                .param("ids", ids)
                .query(rs -> {
                    out.put(rs.getObject("id", UUID.class), new AssignmentMeta(rs.getString("title"),
                            rs.getString("subject"), rs.getInt("grade"), rs.getString("status"),
                            rs.getTimestamp("updated_at").toInstant()));
                });
        return out;
    }
}
