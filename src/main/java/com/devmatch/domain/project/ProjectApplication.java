package com.devmatch.domain.project;

import com.devmatch.common.entity.BaseEntity;
import com.devmatch.common.error.ApiException;
import com.devmatch.common.error.ErrorCode;
import com.devmatch.domain.user.User;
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

/**
 * P3: {@code Application} 에서 이름 변경. 테이블명도 {@code project_applications} 로 이관
 * (V3 Flyway migration).
 */
@Getter
@Entity
@Table(name = "project_applications")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ProjectApplication extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id")
    private Project project;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "applicant_id")
    private User applicant;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "role_id")
    private ProjectRole role;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ApplicationStatus status;

    @Column(length = 1000)
    private String message;

    public static ProjectApplication create(Project project, User applicant, ProjectRole role, String message) {
        if (project == null || applicant == null || role == null) {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "project/applicant/role required");
        }
        ProjectApplication a = new ProjectApplication();
        a.project = project;
        a.applicant = applicant;
        a.role = role;
        a.status = ApplicationStatus.PENDING;
        a.message = message;
        return a;
    }

    public void accept() {
        if (status != ApplicationStatus.PENDING) {
            throw new ApiException(ErrorCode.CONFLICT,
                "only PENDING application can be accepted; current=" + status);
        }
        this.status = ApplicationStatus.ACCEPTED;
    }

    public void reject() {
        if (status != ApplicationStatus.PENDING) {
            throw new ApiException(ErrorCode.CONFLICT,
                "only PENDING application can be rejected; current=" + status);
        }
        this.status = ApplicationStatus.REJECTED;
    }
}
