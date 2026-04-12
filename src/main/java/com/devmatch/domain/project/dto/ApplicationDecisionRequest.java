package com.devmatch.domain.project.dto;

/**
 * 수락/거절 API 의 확장 여지를 위한 placeholder. 현재는 sub-reason(선택)만 받는다.
 */
public record ApplicationDecisionRequest(String reason) {
}
