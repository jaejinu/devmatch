package com.devmatch.domain.user;

import com.devmatch.common.entity.BaseEntity;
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
import jakarta.persistence.Table;
import java.util.HashSet;
import java.util.Set;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "users")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(nullable = false, unique = true)
    private String nickname;

    private String avatarUrl;

    @Column(unique = true)
    private String githubId;

    private String githubUsername;

    @Column(length = 1000)
    private String bio;

    private String portfolio;

    @Enumerated(EnumType.STRING)
    private ExperienceLevel experienceLevel;

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "user_preferred_roles", joinColumns = @JoinColumn(name = "user_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "role")
    private Set<Role> preferredRoles = new HashSet<>();

    /**
     * OAuth 최초 로그인 시 GitHub attribute로부터 User 엔티티를 생성하는 정적 팩토리.
     * 기존 필드/제약을 그대로 사용하며, 필수 값만 세팅한다.
     */
    public static User createFromGithub(String githubId,
                                        String githubUsername,
                                        String email,
                                        String avatarUrl) {
        User user = new User();
        user.githubId = githubId;
        user.githubUsername = githubUsername;
        user.email = email;
        user.nickname = githubUsername;
        user.avatarUrl = avatarUrl;
        return user;
    }
}
