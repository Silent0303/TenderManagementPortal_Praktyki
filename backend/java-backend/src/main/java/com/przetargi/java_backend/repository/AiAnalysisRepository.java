package com.przetargi.java_backend.repository;

import com.przetargi.java_backend.entity.AiAnalysis;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

public interface AiAnalysisRepository extends JpaRepository<AiAnalysis, Long> {
    List<AiAnalysis> findByOwnerUserIdOrderByCreatedAtDesc(Long ownerUserId);
    Optional<AiAnalysis> findByIdAndOwnerUserId(Long id, Long ownerUserId);

    long countByOwnerUserIdAndCreatedAtGreaterThanEqual(Long ownerUserId, OffsetDateTime since);

    @Query("SELECT COALESCE(SUM(COALESCE(a.totalTokens, 0)), 0) FROM AiAnalysis a WHERE a.ownerUserId = :ownerUserId AND a.createdAt >= :since")
    long sumMonthlyTokensByOwner(@Param("ownerUserId") Long ownerUserId, @Param("since") OffsetDateTime since);

    @Query("SELECT COALESCE(SUM(COALESCE(a.totalTokens, 0)), 0) FROM AiAnalysis a WHERE a.aiConfigId = :aiConfigId AND a.createdAt >= :since")
    long sumMonthlyTokensByConfig(@Param("aiConfigId") Long aiConfigId, @Param("since") OffsetDateTime since);

    @Query("SELECT a.aiConfigId, COALESCE(SUM(COALESCE(a.totalTokens, 0)), 0) FROM AiAnalysis a WHERE a.aiConfigId IS NOT NULL AND a.createdAt >= :since GROUP BY a.aiConfigId")
    List<Object[]> sumMonthlyTokensGroupedByConfig(@Param("since") OffsetDateTime since);
}
