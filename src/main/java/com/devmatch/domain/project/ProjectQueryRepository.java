package com.devmatch.domain.project;

import com.querydsl.core.BooleanBuilder;
import com.querydsl.jpa.impl.JPAQuery;
import com.querydsl.jpa.impl.JPAQueryFactory;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

/**
 * Querydsl 기반 Project 검색. 본격적인 전문 검색(가중치, 형태소 등)은 P5 ES 가 담당.
 * 여기서는 간단한 필터(Status/Category/techStackIds/title·description contains) + 페이징만 지원.
 */
@Repository
public class ProjectQueryRepository {

    private final JPAQueryFactory queryFactory;

    public ProjectQueryRepository(EntityManager em) {
        this.queryFactory = new JPAQueryFactory(em);
    }

    public Page<Project> search(ProjectStatus status,
                                ProjectCategory category,
                                Set<Long> techStackIds,
                                String query,
                                Pageable pageable) {
        QProject p = QProject.project;
        BooleanBuilder where = buildWhere(status, category, techStackIds, query);

        JPAQuery<Project> content = queryFactory.selectFrom(p).distinct()
            .where(where)
            .orderBy(p.id.desc())
            .offset(pageable.getOffset())
            .limit(pageable.getPageSize());

        List<Project> rows = content.fetch();

        Long total = queryFactory.select(p.countDistinct())
            .from(p)
            .where(where)
            .fetchOne();
        return new PageImpl<>(rows, pageable, total == null ? 0L : total);
    }

    private BooleanBuilder buildWhere(ProjectStatus status,
                                      ProjectCategory category,
                                      Set<Long> techStackIds,
                                      String query) {
        QProject p = QProject.project;
        BooleanBuilder where = new BooleanBuilder();
        if (status != null) {
            where.and(p.status.eq(status));
        }
        if (category != null) {
            where.and(p.category.eq(category));
        }
        if (query != null && !query.isBlank()) {
            String q = query.trim().toLowerCase();
            where.and(p.title.lower().contains(q).or(p.description.lower().contains(q)));
        }
        if (techStackIds != null && !techStackIds.isEmpty()) {
            // @ElementCollection Set<Long> → projects having ANY requested tech id.
            where.and(p.techStackIds.any().in(techStackIds));
        }
        return where;
    }
}
