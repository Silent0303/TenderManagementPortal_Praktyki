package com.przetargi.java_backend.repository;

import com.przetargi.java_backend.entity.Tender;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface TenderRepository extends JpaRepository<Tender, Long> {
    boolean existsByExternalId(String externalId);
    Optional<Tender> findByExternalId(String externalId);
}