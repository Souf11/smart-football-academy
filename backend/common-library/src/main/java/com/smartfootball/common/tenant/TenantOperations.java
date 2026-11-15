package com.smartfootball.common.tenant;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import java.util.UUID;
import java.util.function.Consumer;

@Component
public class TenantOperations {
    private final JdbcTemplate jdbc;
    public TenantOperations(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    public void register(UUID tenant) {
        Integer count = jdbc.queryForObject("select count(*) from tenant_registry where academy_id = ?", Integer.class, tenant);
        if (count != null && count == 0) {
            try { jdbc.update("insert into tenant_registry(academy_id) values (?)", tenant); }
            catch (org.springframework.dao.DuplicateKeyException ignored) { /* concurrent first request */ }
        }
    }
    public void forEachTenant(Consumer<UUID> work) {
        jdbc.query("select academy_id from tenant_registry", (rs, row) -> rs.getObject(1, UUID.class))
                .forEach(tenant -> TenantContext.runAs(tenant, () -> work.accept(tenant)));
    }
}
