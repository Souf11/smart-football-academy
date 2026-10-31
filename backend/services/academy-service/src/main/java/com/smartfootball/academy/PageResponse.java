package com.smartfootball.academy;

import java.util.List;
import org.springframework.data.domain.Page;

public record PageResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages) {
    static <T> PageResponse<T> of(Page<T> value) {
        return new PageResponse<>(value.getContent(), value.getNumber(), value.getSize(),
                value.getTotalElements(), value.getTotalPages());
    }
}
