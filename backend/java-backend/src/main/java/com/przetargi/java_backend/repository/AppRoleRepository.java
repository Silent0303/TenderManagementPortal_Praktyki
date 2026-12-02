package com.przetargi.java_backend.repository;

import com.przetargi.java_backend.entity.AppRole;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AppRoleRepository extends JpaRepository<AppRole, Long> {
    List<AppRole> findAllByOrderByIdAsc();
    Optional<AppRole> findByNameIgnoreCase(String name);
    boolean existsByNameIgnoreCase(String name);
}
