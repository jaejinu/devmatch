package com.devmatch.domain.project;

import com.devmatch.common.entity.BaseEntity;
import com.devmatch.common.error.ApiException;
import com.devmatch.common.error.ErrorCode;
import com.devmatch.domain.user.User;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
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
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "projects")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Project extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "host_id")
    private User host;

    @Column(nullable = false)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ProjectStatus status;

    @Enumerated(EnumType.STRING)
    private ProjectCategory category;

    private Integer durationWeeks;

    private LocalDate startDate;

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "project_tech_stacks", joinColumns = @JoinColumn(name = "project_id"))
    @Column(name = "tech_stack_id")
    private Set<Long> techStackIds = new HashSet<>();

    /**
     * 신규 프로젝트 생성 팩토리. 기본 상태 RECRUITING.
     */
    public static Project create(User host,
                                 String title,
                                 String description,
                                 ProjectCategory category,
                                 Integer durationWeeks,
                                 LocalDate startDate,
                                 Set<Long> techStackIds) {
        if (host == null) {
            throw new ApiException(ErrorCode.UNAUTHORIZED, "host required");
        }
        if (title == null || title.isBlank()) {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "title required");
        }
        Project p = new Project();
        p.host = host;
        p.title = title.trim();
        p.description = description;
        p.category = category;
        p.durationWeeks = durationWeeks;
        p.startDate = startDate;
        p.status = ProjectStatus.RECRUITING;
        if (techStackIds != null) {
            p.techStackIds = new HashSet<>(techStackIds);
        }
        return p;
    }

    /**
     * 프로젝트 메타 정보 부분 수정. null 값은 무시.
     */
    public void updateDetails(String title,
                              String description,
                              ProjectCategory category,
                              Integer durationWeeks,
                              LocalDate startDate,
                              Set<Long> techStackIds) {
        if (title != null && !title.isBlank()) {
            this.title = title.trim();
        }
        if (description != null) {
            this.description = description;
        }
        if (category != null) {
            this.category = category;
        }
        if (durationWeeks != null) {
            this.durationWeeks = durationWeeks;
        }
        if (startDate != null) {
            this.startDate = startDate;
        }
        if (techStackIds != null) {
            this.techStackIds = new HashSet<>(techStackIds);
        }
    }

    public void closeRecruiting() {
        if (this.status != ProjectStatus.RECRUITING) {
            throw new ApiException(ErrorCode.CONFLICT,
                "only RECRUITING project can be closed; current=" + this.status);
        }
        this.status = ProjectStatus.CLOSED;
    }

    public void startProject() {
        if (this.status != ProjectStatus.RECRUITING) {
            throw new ApiException(ErrorCode.CONFLICT,
                "only RECRUITING project can start; current=" + this.status);
        }
        this.status = ProjectStatus.IN_PROGRESS;
    }

    public void completeProject() {
        if (this.status != ProjectStatus.IN_PROGRESS) {
            throw new ApiException(ErrorCode.CONFLICT,
                "only IN_PROGRESS project can complete; current=" + this.status);
        }
        this.status = ProjectStatus.COMPLETED;
    }

    public void reopen() {
        if (this.status != ProjectStatus.CLOSED) {
            throw new ApiException(ErrorCode.CONFLICT,
                "only CLOSED project can reopen; current=" + this.status);
        }
        this.status = ProjectStatus.RECRUITING;
    }

    public boolean isHostedBy(Long userId) {
        return host != null && host.getId() != null && host.getId().equals(userId);
    }
}
