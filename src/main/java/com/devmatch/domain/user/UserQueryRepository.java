package com.devmatch.domain.user;

import com.querydsl.jpa.impl.JPAQueryFactory;
import jakarta.persistence.EntityManager;
import java.util.Collection;
import java.util.List;
import org.springframework.stereotype.Repository;

/**
 * Querydsl 기반 User 조회. P3(matching/search) 및 후속 페이즈에서 확장 예정.
 */
@Repository
public class UserQueryRepository {

    private final JPAQueryFactory queryFactory;

    public UserQueryRepository(EntityManager em) {
        this.queryFactory = new JPAQueryFactory(em);
    }

    public List<User> findAllByIds(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        QUser u = QUser.user;
        return queryFactory.selectFrom(u)
            .where(u.id.in(ids))
            .fetch();
    }
}
