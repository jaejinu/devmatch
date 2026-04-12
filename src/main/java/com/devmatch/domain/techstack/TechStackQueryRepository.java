package com.devmatch.domain.techstack;

import com.devmatch.domain.user.QTechStack;
import com.devmatch.domain.user.TechCategory;
import com.devmatch.domain.user.TechStack;
import com.querydsl.core.BooleanBuilder;
import com.querydsl.jpa.impl.JPAQuery;
import com.querydsl.jpa.impl.JPAQueryFactory;
import jakarta.persistence.EntityManager;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

/**
 * Querydsl 기반 TechStack 검색/자동완성 쿼리.
 */
@Repository
public class TechStackQueryRepository {

    private final JPAQueryFactory queryFactory;

    public TechStackQueryRepository(EntityManager em) {
        this.queryFactory = new JPAQueryFactory(em);
    }

    /**
     * {@code prefix} 로 시작하는 TechStack 이름을 대소문자 무시로 찾아 알파벳 순 {@code limit} 개 반환.
     */
    public List<TechStack> autocomplete(String prefix, int limit) {
        QTechStack ts = QTechStack.techStack;
        String safe = prefix == null ? "" : prefix.trim();
        int cap = limit <= 0 ? 10 : Math.min(limit, 50);

        return queryFactory.selectFrom(ts)
            .where(ts.name.lower().startsWith(safe.toLowerCase()))
            .orderBy(ts.name.asc())
            .limit(cap)
            .fetch();
    }

    /**
     * 카테고리 필터 + 이름 contains 검색 (대소문자 무시).
     */
    public Page<TechStack> search(TechCategory category, String query, Pageable pageable) {
        QTechStack ts = QTechStack.techStack;
        BooleanBuilder where = new BooleanBuilder();
        if (category != null) {
            where.and(ts.category.eq(category));
        }
        if (query != null && !query.isBlank()) {
            where.and(ts.name.lower().contains(query.toLowerCase()));
        }

        JPAQuery<TechStack> content = queryFactory.selectFrom(ts)
            .where(where)
            .orderBy(ts.name.asc())
            .offset(pageable.getOffset())
            .limit(pageable.getPageSize());

        List<TechStack> rows = content.fetch();

        Long total = queryFactory.select(ts.count()).from(ts).where(where).fetchOne();
        return new PageImpl<>(rows, pageable, total == null ? 0L : total);
    }
}
