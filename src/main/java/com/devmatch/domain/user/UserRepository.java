package com.devmatch.domain.user;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * P1 최소 구현. P2 에서 Querydsl 기반 검색 쿼리 등이 추가될 예정.
 */
public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByGithubId(String githubId);

    Optional<User> findByEmail(String email);
}
