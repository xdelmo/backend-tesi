package com.apexflow.dto;

import com.apexflow.model.User;

import java.time.Instant;

public record LoginResponse(String token, Instant expiresAt, User user) {
}
