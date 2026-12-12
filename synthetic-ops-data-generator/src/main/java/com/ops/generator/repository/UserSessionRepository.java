package com.ops.generator.repository;

import com.ops.generator.model.SessionStatus;
import com.ops.generator.model.UserSession;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;

/**
 * Repository for querying and managing {@link UserSession} records.
 */
public interface UserSessionRepository extends JpaRepository<UserSession, String> {

    long countByExpiresAtBefore(Instant cutoff);

    long countByExpiresAtGreaterThanEqual(Instant cutoff);

    long countByStatus(SessionStatus status);
}
