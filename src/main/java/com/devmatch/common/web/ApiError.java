package com.devmatch.common.web;

public record ApiError(String code, String message, int status) {
}
