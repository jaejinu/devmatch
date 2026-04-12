package com.devmatch.domain.user;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

public interface UserTechStackRepository extends JpaRepository<UserTechStack, Long> {

    List<UserTechStack> findAllByUser(User user);

    List<UserTechStack> findAllByUserId(Long userId);

    Optional<UserTechStack> findByUserAndTechStack(User user, TechStack techStack);

    @Transactional
    void deleteAllByUser(User user);
}
