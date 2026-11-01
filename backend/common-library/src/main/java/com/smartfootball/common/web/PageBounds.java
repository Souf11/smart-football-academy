package com.smartfootball.common.web;

/** Keeps collection requests within the offset range supported by JPA. */
public final class PageBounds {
    private PageBounds() { }

    public static void validate(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new IllegalArgumentException("page must be nonnegative and size between 1 and 100");
        }
        if ((long) page * size > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("The requested page exceeds the supported offset range");
        }
    }
}
