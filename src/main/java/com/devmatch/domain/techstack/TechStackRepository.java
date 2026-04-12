package com.devmatch.domain.techstack;

import com.devmatch.domain.user.TechStack;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TechStackRepository extends JpaRepository<TechStack, Long> {

    List<TechStack> findAllByIdIn(Collection<Long> ids);

    Optional<TechStack> findByName(String name);

    Optional<TechStack> findByNameIgnoreCase(String name);

    boolean existsByName(String name);
}
