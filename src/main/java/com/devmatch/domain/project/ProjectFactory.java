package com.devmatch.domain.project;

import com.devmatch.domain.user.User;
import java.time.LocalDate;
import java.util.Set;

/**
 * P3: Project 생성 팩토리. 엔티티에 이미 public static create 가 있지만 일관성을 위해
 * 동일 signature 래퍼를 제공한다. (P2 reflection 패턴과 다르게 Project 엔티티의 정적 팩토리를
 * 위임 호출 — 엔티티 자체가 P3 소유이므로 public 팩토리를 직접 추가했다.)
 */
public final class ProjectFactory {

    private ProjectFactory() {
    }

    public static Project create(User host,
                                 String title,
                                 String description,
                                 ProjectCategory category,
                                 Integer durationWeeks,
                                 LocalDate startDate,
                                 Set<Long> techStackIds) {
        return Project.create(host, title, description, category, durationWeeks, startDate, techStackIds);
    }
}
