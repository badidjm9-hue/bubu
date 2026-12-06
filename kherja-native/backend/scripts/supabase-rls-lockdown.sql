-- BUBU on Supabase: deny-all lockdown of the Data API. IDEMPOTENT (safe to re-run after every release that adds tables).
-- Run in the Supabase SQL editor (as the `postgres` role) AFTER the API has booted once and created its tables.
-- Model: the Node API connects server-side as `postgres` (table owner, bypasses RLS). The browser/app-facing roles
-- `anon` and `authenticated` (and the auto-generated REST/GraphQL API) must have NO access to any BUBU table.
-- RLS is enabled with NO policies = deny everything for non-owner roles. We do not use Supabase Auth/Storage/Realtime.
-- Tested locally on PostgreSQL 16 (with stand-in anon/authenticated roles). NOT yet run on a real Supabase project.

-- 1. RLS ON for every ordinary/partitioned table in public (owner `postgres` is unaffected).
DO $$
DECLARE r record;
BEGIN
  FOR r IN SELECT c.relname
           FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
           WHERE n.nspname = 'public' AND c.relkind IN ('r', 'p')
  LOOP
    EXECUTE format('ALTER TABLE public.%I ENABLE ROW LEVEL SECURITY', r.relname);
  END LOOP;
END $$;

-- 2. Take away every privilege of the API roles on public objects (defence in depth: even if RLS were disabled by mistake).
--    Skips roles that do not exist (so the script also runs on a plain Postgres).
DO $$
DECLARE role_name text;
BEGIN
  FOREACH role_name IN ARRAY ARRAY['anon', 'authenticated'] LOOP
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = role_name) THEN
      EXECUTE format('REVOKE ALL ON ALL TABLES    IN SCHEMA public FROM %I', role_name);
      EXECUTE format('REVOKE ALL ON ALL SEQUENCES IN SCHEMA public FROM %I', role_name);
      EXECUTE format('REVOKE ALL ON ALL FUNCTIONS IN SCHEMA public FROM %I', role_name);
      EXECUTE format('ALTER DEFAULT PRIVILEGES IN SCHEMA public REVOKE ALL ON TABLES    FROM %I', role_name);
      EXECUTE format('ALTER DEFAULT PRIVILEGES IN SCHEMA public REVOKE ALL ON SEQUENCES FROM %I', role_name);
      EXECUTE format('ALTER DEFAULT PRIVILEGES IN SCHEMA public REVOKE ALL ON FUNCTIONS FROM %I', role_name);
      IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'postgres') THEN
        EXECUTE format('ALTER DEFAULT PRIVILEGES FOR ROLE postgres IN SCHEMA public REVOKE ALL ON TABLES    FROM %I', role_name);
        EXECUTE format('ALTER DEFAULT PRIVILEGES FOR ROLE postgres IN SCHEMA public REVOKE ALL ON SEQUENCES FROM %I', role_name);
        EXECUTE format('ALTER DEFAULT PRIVILEGES FOR ROLE postgres IN SCHEMA public REVOKE ALL ON FUNCTIONS FROM %I', role_name);
      END IF;
    END IF;
  END LOOP;
END $$;

-- 3. Future tables (the API adds tables on boot in later releases) get RLS automatically.
--    Same pattern as Supabase's documented `rls_auto_enable` event trigger. Needs permission to create event triggers
--    (the dashboard `postgres` role has it); if not allowed, a NOTICE is printed and you must re-run this script per release.
CREATE OR REPLACE FUNCTION public.bubu_rls_auto_enable() RETURNS event_trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = pg_catalog AS $$
DECLARE cmd record;
BEGIN
  FOR cmd IN SELECT * FROM pg_event_trigger_ddl_commands()
             WHERE command_tag IN ('CREATE TABLE', 'CREATE TABLE AS', 'SELECT INTO')
               AND object_type IN ('table', 'partitioned table') AND schema_name = 'public'
  LOOP
    EXECUTE format('ALTER TABLE IF EXISTS %s ENABLE ROW LEVEL SECURITY', cmd.object_identity);
  END LOOP;
END $$;
-- the function must not be callable through the Data API
REVOKE ALL ON FUNCTION public.bubu_rls_auto_enable() FROM PUBLIC;
DO $$
BEGIN
  DROP EVENT TRIGGER IF EXISTS bubu_ensure_rls;
  CREATE EVENT TRIGGER bubu_ensure_rls ON ddl_command_end
    WHEN TAG IN ('CREATE TABLE', 'CREATE TABLE AS', 'SELECT INTO') EXECUTE FUNCTION public.bubu_rls_auto_enable();
EXCEPTION WHEN insufficient_privilege THEN
  RAISE NOTICE 'could not create the event trigger (insufficient privilege): re-run this script after every release that adds tables';
END $$;

-- 4. VERIFY. Both queries must return ZERO rows.
--    a) public tables without RLS
SELECT c.relname AS table_without_rls
FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
WHERE n.nspname = 'public' AND c.relkind IN ('r', 'p') AND NOT c.relrowsecurity;
--    b) any table privilege still held by anon/authenticated on public
SELECT grantee, table_name, privilege_type
FROM information_schema.role_table_grants
WHERE table_schema = 'public' AND grantee IN ('anon', 'authenticated');
