package com.przetargi.java_backend.entity;

import com.przetargi.java_backend.entity.enums.GrantTargetType;
import com.przetargi.java_backend.entity.enums.ResourceType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(
        name = "resource_access_grants",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_resource_access_grant",
                columnNames = {"resource_type", "resource_id", "target_type", "target_id"}
        )
)
public class ResourceAccessGrant {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "resource_type", nullable = false, length = 40)
    private ResourceType resourceType;

    @Column(name = "resource_id", nullable = false)
    private Long resourceId;

    @Enumerated(EnumType.STRING)
    @Column(name = "target_type", nullable = false, length = 20)
    private GrantTargetType targetType;

    @Column(name = "target_id", nullable = false)
    private Long targetId;

    public ResourceAccessGrant() {}

    public ResourceAccessGrant(ResourceType resourceType, Long resourceId, GrantTargetType targetType, Long targetId) {
        this.resourceType = resourceType;
        this.resourceId = resourceId;
        this.targetType = targetType;
        this.targetId = targetId;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public ResourceType getResourceType() { return resourceType; }
    public void setResourceType(ResourceType resourceType) { this.resourceType = resourceType; }

    public Long getResourceId() { return resourceId; }
    public void setResourceId(Long resourceId) { this.resourceId = resourceId; }

    public GrantTargetType getTargetType() { return targetType; }
    public void setTargetType(GrantTargetType targetType) { this.targetType = targetType; }

    public Long getTargetId() { return targetId; }
    public void setTargetId(Long targetId) { this.targetId = targetId; }
}
