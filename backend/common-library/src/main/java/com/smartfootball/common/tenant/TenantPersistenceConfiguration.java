package com.smartfootball.common.tenant;

import org.hibernate.cfg.AvailableSettings;
import org.hibernate.context.spi.CurrentTenantIdentifierResolver;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.hibernate.autoconfigure.HibernatePropertiesCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.datasource.DelegatingDataSource;
import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.UUID;

@Configuration(proxyBeanMethods = false)
@org.springframework.boot.persistence.autoconfigure.EntityScan("com.smartfootball")
@org.springframework.data.jpa.repository.config.EnableJpaRepositories(basePackages = "com.smartfootball", repositoryBaseClass = TenantRepository.class)
public class TenantPersistenceConfiguration {
    @Bean
    HibernatePropertiesCustomizer tenantIdentifierResolver() {
        var resolver = new CurrentTenantIdentifierResolver<UUID>() {
            @Override public UUID resolveCurrentTenantIdentifier() { return TenantContext.currentAcademyId(); }
            @Override public boolean validateExistingCurrentSessions() { return true; }
        };
        return properties -> properties.put(AvailableSettings.MULTI_TENANT_IDENTIFIER_RESOLVER, resolver);
    }

    /** Set the PostgreSQL RLS context on every pool checkout, including after a tenant switch. */
    @Bean
    static BeanPostProcessor tenantDataSourceWrapper() {
        return new BeanPostProcessor() {
            @Override public Object postProcessAfterInitialization(Object bean, String name) {
                if (!(bean instanceof DataSource source) || bean instanceof TenantDataSource) return bean;
                return new TenantDataSource(source);
            }
        };
    }

    private static class TenantDataSource extends DelegatingDataSource {
        TenantDataSource(DataSource target) { super(target); }
        @Override public Connection getConnection() throws SQLException { return prepare(super.getConnection()); }
        @Override public Connection getConnection(String user, String password) throws SQLException { return prepare(super.getConnection(user, password)); }
        private Connection prepare(Connection connection) throws SQLException {
            try {
                if ("PostgreSQL".equals(connection.getMetaData().getDatabaseProductName())) {
                    try (var statement = connection.prepareStatement("select set_config('app.academy_id', ?, false)")) {
                        statement.setString(1, TenantContext.currentAcademyId().toString());
                        statement.execute();
                    }
                }
                return connection;
            } catch (SQLException e) { connection.close(); throw e; }
        }
    }
}
