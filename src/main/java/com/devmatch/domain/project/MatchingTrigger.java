package com.devmatch.domain.project;

/**
 * P4 가 구현: 프로젝트 단위 매칭 점수 재계산 트리거. P3 에서는 인터페이스만 공개하고
 * {@code Optional<MatchingTrigger>} 로 주입받아, 미구현 상태에서도 부팅/테스트가 가능하다.
 */
public interface MatchingTrigger {

    void recomputeForProject(Long projectId);
}
