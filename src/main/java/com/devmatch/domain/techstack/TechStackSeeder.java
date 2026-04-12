package com.devmatch.domain.techstack;

import com.devmatch.domain.user.TechCategory;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * 런타임 기본 seed 는 Flyway {@code V2__techstack_seed.sql} 이 담당한다.
 * 본 시더는 통합 테스트 / Flyway 가 꺼진 프로필에서 동일 카탈로그를 보장하기 위한 보조 수단이며,
 * {@code devmatch.seeder.enabled=true} (기본 false) 일 때만 동작한다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TechStackSeeder {

    private final TechStackService techStackService;

    @Value("${devmatch.seeder.enabled:false}")
    private boolean enabled;

    private static final Map<TechCategory, List<String>> SEED = Map.of(
        TechCategory.LANGUAGE, List.of(
            "Java", "Kotlin", "JavaScript", "TypeScript", "Python",
            "Go", "Rust", "C++", "C#", "Swift", "Ruby", "PHP"),
        TechCategory.FRAMEWORK, List.of(
            "Spring", "Spring Boot", "Spring Security", "Spring Batch",
            "Django", "FastAPI", "Express", "React", "Vue", "Next.js",
            "Svelte", "Angular", "Flutter", "React Native"),
        TechCategory.INFRA, List.of(
            "Docker", "Kubernetes", "AWS", "GCP", "Terraform", "Nginx"),
        TechCategory.DB, List.of(
            "PostgreSQL", "MySQL", "MongoDB", "Redis", "Elasticsearch"),
        TechCategory.ETC, List.of(
            "GraphQL", "gRPC", "Kafka", "RabbitMQ")
    );

    @EventListener(ApplicationReadyEvent.class)
    public void seed() {
        if (!enabled) {
            return;
        }
        int created = 0;
        for (Map.Entry<TechCategory, List<String>> entry : SEED.entrySet()) {
            TechCategory cat = entry.getKey();
            for (String name : entry.getValue()) {
                var before = techStackService.autocomplete(name, 1);
                if (before.isEmpty() || !before.get(0).getName().equalsIgnoreCase(name)) {
                    techStackService.upsertByName(name, cat);
                    created++;
                }
            }
        }
        log.info("TechStackSeeder seeded/ensured {} entries", created);
    }
}
