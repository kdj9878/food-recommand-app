package com.recommendfood.backend.member.internal.application;

public record MemberProfileCommand(String name, String gender, Integer birthYear) {
}
