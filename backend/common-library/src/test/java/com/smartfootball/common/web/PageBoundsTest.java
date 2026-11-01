package com.smartfootball.common.web;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PageBoundsTest {
    @ParameterizedTest
    @CsvSource({"-1,20", "0,0", "0,101", "2147483647,100", "21474837,100"})
    void rejectsInvalidAndOverflowingPageRequests(int page, int size) {
        assertThatThrownBy(() -> PageBounds.validate(page, size)).isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @CsvSource({"0,20", "1,100", "2147483647,1", "21474836,100"})
    void acceptsPageRequestsWithinJpaOffsetRange(int page, int size) {
        assertThatCode(() -> PageBounds.validate(page, size)).doesNotThrowAnyException();
    }
}
