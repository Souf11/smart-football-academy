package com.smartfootball.common.tenant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import java.util.UUID;
import java.util.function.Consumer;

@Component
public class TenantOperations {
    private static final Logger LOG = LoggerFactory.getLogger(TenantOperations.class);
    private final JdbcTemplate jdbc;
    public TenantOperations(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    public void register(UUID tenant) {
        Integer count = jdbc.queryForObject("select count(*) from tenant_registry where academy_id = ?", Integer.class, tenant);
        if (count != null && count == 0) {
            try { jdbc.update("insert into tenant_registry(academy_id) values (?)", tenant); }
            catch (org.springframework.dao.DuplicateKeyException ignored) { /* concurrent first request */ }
        }
    }
    /** Runs scheduled work for every academy; a failure in one academy is logged and does not stop the others. */
    public void forEachTenant(Consumer<UUID> work) {
        jdbc.query("select academy_id from tenant_registry", (rs, row) -> rs.getObject(1, UUID.class))
                .forEach(tenant -> {
                    try { TenantContext.runAs(tenant, () -> work.accept(tenant)); }
                    catch (RuntimeException e) { LOG.error("Scheduled work failed for academy {}", tenant, e); }
                });
    }
}
