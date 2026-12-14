package com.codeleap.user.dto;

public record LoginResponse(String token, UserVO user) {
}
