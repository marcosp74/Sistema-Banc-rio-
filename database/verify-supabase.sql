-- Consultas somente de leitura para conferir o esquema atual do Supabase.
-- Execute cada SELECT separadamente no SQL Editor.

select table_name, column_name, data_type, is_nullable, column_default
from information_schema.columns
where table_schema = 'public'
  and table_name in ('expenses', 'profiles', 'daily_limits')
order by table_name, ordinal_position;

select schemaname, tablename, policyname, roles, cmd, qual, with_check
from pg_policies
where schemaname = 'public'
  and tablename in ('expenses', 'profiles', 'daily_limits')
order by tablename, policyname;
