package com.recommendfood.backend.member;

import java.util.UUID;

public record MemberDeletedEvent(UUID memberId) {
}
