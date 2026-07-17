-- RLS is defense in depth. The application also includes user_id in every repository query.
-- The runtime role must not be a superuser and must not have BYPASSRLS.

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'finance_app') THEN
        GRANT USAGE ON SCHEMA public TO finance_app;
        GRANT SELECT, INSERT, UPDATE, DELETE ON
            app_user, user_role, user_token, user_financial_setting,
            annual_financial_plan, expense_category, payment_method, expense,
            security_audit_event, outbox_event, spring_session, spring_session_attributes
            TO finance_app;
    END IF;
END
$$;

ALTER TABLE user_financial_setting ENABLE ROW LEVEL SECURITY;
ALTER TABLE user_financial_setting FORCE ROW LEVEL SECURITY;
CREATE POLICY user_financial_setting_isolation ON user_financial_setting
    FOR ALL
    USING (user_id = NULLIF(current_setting('app.user_id', true), '')::uuid)
    WITH CHECK (user_id = NULLIF(current_setting('app.user_id', true), '')::uuid);

ALTER TABLE annual_financial_plan ENABLE ROW LEVEL SECURITY;
ALTER TABLE annual_financial_plan FORCE ROW LEVEL SECURITY;
CREATE POLICY annual_financial_plan_isolation ON annual_financial_plan
    FOR ALL
    USING (user_id = NULLIF(current_setting('app.user_id', true), '')::uuid)
    WITH CHECK (user_id = NULLIF(current_setting('app.user_id', true), '')::uuid);

ALTER TABLE expense_category ENABLE ROW LEVEL SECURITY;
ALTER TABLE expense_category FORCE ROW LEVEL SECURITY;
CREATE POLICY expense_category_isolation ON expense_category
    FOR ALL
    USING (user_id = NULLIF(current_setting('app.user_id', true), '')::uuid)
    WITH CHECK (user_id = NULLIF(current_setting('app.user_id', true), '')::uuid);

ALTER TABLE payment_method ENABLE ROW LEVEL SECURITY;
ALTER TABLE payment_method FORCE ROW LEVEL SECURITY;
CREATE POLICY payment_method_isolation ON payment_method
    FOR ALL
    USING (user_id = NULLIF(current_setting('app.user_id', true), '')::uuid)
    WITH CHECK (user_id = NULLIF(current_setting('app.user_id', true), '')::uuid);

ALTER TABLE expense ENABLE ROW LEVEL SECURITY;
ALTER TABLE expense FORCE ROW LEVEL SECURITY;
CREATE POLICY expense_isolation ON expense
    FOR ALL
    USING (user_id = NULLIF(current_setting('app.user_id', true), '')::uuid)
    WITH CHECK (user_id = NULLIF(current_setting('app.user_id', true), '')::uuid);
