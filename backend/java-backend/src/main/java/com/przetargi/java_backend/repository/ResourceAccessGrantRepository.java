package com.przetargi.java_backend.repository;

import com.przetargi.java_backend.entity.ResourceAccessGrant;
import com.przetargi.java_backend.entity.enums.GrantTargetType;
import com.przetargi.java_backend.entity.enums.ResourceType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface ResourceAccessGrantRepository extends JpaRepository<ResourceAccessGrant, Long> {

    List<ResourceAccessGrant> findByResourceType(ResourceType resourceType);

    List<ResourceAccessGrant> findByResourceTypeAndResourceId(ResourceType resourceType, Long resourceId);

    List<ResourceAccessGrant> findByTargetTypeAndTargetId(GrantTargetType targetType, Long targetId);

    List<ResourceAccessGrant> findByTargetTypeAndTargetIdAndResourceType(
            GrantTargetType targetType,
            Long targetId,
            ResourceType resourceType
    );

    List<ResourceAccessGrant> findByTargetTypeAndTargetIdInAndResourceType(
            GrantTargetType targetType,
            Collection<Long> targetIds,
            ResourceType resourceType
    );

    boolean existsByResourceTypeAndResourceIdAndTargetTypeAndTargetId(
            ResourceType resourceType,
            Long resourceId,
            GrantTargetType targetType,
            Long targetId
    );

    boolean existsByResourceTypeAndResourceIdAndTargetTypeAndTargetIdIn(
            ResourceType resourceType,
            Long resourceId,
            GrantTargetType targetType,
            Collection<Long> targetIds
    );

    void deleteByResourceTypeAndResourceId(ResourceType resourceType, Long resourceId);

    void deleteByTargetTypeAndTargetId(GrantTargetType targetType, Long targetId);

    void deleteByTargetTypeAndTargetIdAndResourceType(
            GrantTargetType targetType,
            Long targetId,
            ResourceType resourceType
    );
}
