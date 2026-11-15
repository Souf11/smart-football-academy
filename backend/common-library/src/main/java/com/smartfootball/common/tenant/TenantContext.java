package com.smartfootball.common.tenant;

import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;

/** Tenant IDs come from verified JWTs or trusted broker messages, never HTTP headers. */
public final class TenantContext {
    public static final UUID SYSTEM = new UUID(0, 0);
    private static final ThreadLocal<UUID> CURRENT = new ThreadLocal<>();
    private TenantContext() {}

    public static UUID currentAcademyId() { return Objects.requireNonNullElse(CURRENT.get(), SYSTEM); }
    public static UUID requireAcademyId() {
        UUID tenant = currentAcademyId();
        if (SYSTEM.equals(tenant)) throw new IllegalStateException("An academy context is required.");
        return tenant;
    }
    public static <T> T withTenant(UUID academyId, Supplier<T> work) {
        Objects.requireNonNull(academyId, "academyId");
        if (SYSTEM.equals(academyId)) throw new IllegalArgumentException("The system academy is reserved.");
        UUID previous = CURRENT.get();
        CURRENT.set(academyId);
        try { return work.get(); }
        finally { if (previous == null) CURRENT.remove(); else CURRENT.set(previous); }
    }
    public static void runAs(UUID academyId, Runnable work) { withTenant(academyId, () -> { work.run(); return null; }); }
}
