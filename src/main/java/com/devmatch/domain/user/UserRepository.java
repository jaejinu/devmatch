package com.devmatch.domain.user;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * P1 최소 구현. P2 에서 nickname 조회/중복 체크 메서드 추가.
 * (findAllById(Iterable) 는 JpaRepository 기본 제공.)
 */
public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByGithubId(String githubId);

    Optional<User> findByEmail(String email);

    Optional<User> findByNickname(String nickname);

    boolean existsByNickname(String nickname);
}
