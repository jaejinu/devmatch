package com.devmatch.domain.project;

import com.devmatch.common.entity.BaseEntity;
import com.devmatch.common.error.ApiException;
import com.devmatch.common.error.ErrorCode;
import com.devmatch.domain.user.Role;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "project_roles")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ProjectRole extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id")
    private Project project;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    @Column(nullable = false)
    private int count;

    @Column(nullable = false)
    private int filled;

    @Column(length = 500)
    private String description;

    public static ProjectRole create(Project project, Role role, int count, String description) {
        if (project == null) {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "project required");
        }
        if (role == null) {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "role required");
        }
        if (count <= 0) {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "role count must be >= 1");
        }
        ProjectRole r = new ProjectRole();
        r.project = project;
        r.role = role;
        r.count = count;
        r.filled = 0;
        r.description = description;
        return r;
    }

    public boolean isOpen() {
        return filled < count;
    }

    public void incrementFilled() {
        if (filled >= count) {
            throw new ApiException(ErrorCode.CONFLICT, "role full");
        }
        this.filled = this.filled + 1;
    }

    public void decrementFilled() {
        if (filled <= 0) {
            throw new ApiException(ErrorCode.CONFLICT, "role already empty");
        }
        this.filled = this.filled - 1;
    }
}
