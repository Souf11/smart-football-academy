-- Deploy application databases with a non-superuser, non-BYPASSRLS login.
-- FORCE also constrains the table owner. Flyway uses the same owner by default.
DO $$
DECLARE tenant_table RECORD;
BEGIN
    FOR tenant_table IN
        SELECT table_name FROM information_schema.columns
        WHERE table_schema = current_schema() AND column_name = 'academy_id'
          AND table_name <> 'tenant_registry'
    LOOP
        EXECUTE format('ALTER TABLE %I ENABLE ROW LEVEL SECURITY', tenant_table.table_name);
        EXECUTE format('ALTER TABLE %I FORCE ROW LEVEL SECURITY', tenant_table.table_name);
        EXECUTE format(
            'CREATE POLICY academy_isolation ON %I USING (academy_id = NULLIF(current_setting(''app.academy_id'', true), '''')::uuid) WITH CHECK (academy_id = NULLIF(current_setting(''app.academy_id'', true), '''')::uuid)',
            tenant_table.table_name);
    END LOOP;
END $$;
