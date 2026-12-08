-- Starcode42: proposta inicial para Supabase/PostgreSQL.
-- Revisar antes de executar. Não contém dados reais.

create table public.profiles (
    id uuid primary key references auth.users (id) on delete cascade,
    display_name text not null check (char_length(trim(display_name)) between 1 and 80),
    phone text,
    postal_code text check (postal_code is null or postal_code ~ '^[0-9]{8}$'),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

create table public.expenses (
    id uuid primary key default gen_random_uuid(),
    user_id uuid not null references auth.users (id) on delete cascade,
    source_notification_id text,
    received_at timestamptz not null,
    type text not null check (type in (
        'compra', 'compra_credito', 'compra_debito', 'pagamento_fatura',
        'liberacao_limite', 'nao_identificado'
    )),
    status text not null check (status in (
        'aprovada', 'recebido', 'pago', 'processamento', 'cancelada',
        'pendente', 'nao_confirmada', 'nao_identificado'
    )),
    amount numeric(12, 2) check (amount is null or amount >= 0),
    establishment text,
    latitude double precision,
    longitude double precision,
    constraint expenses_coordinates_pair check (
        (latitude is null and longitude is null)
        or (
            latitude is not null and longitude is not null
            and latitude between -90 and 90
            and longitude between -180 and 180
        )
    )
);

create index expenses_user_received_at_idx
    on public.expenses (user_id, received_at desc);

create index expenses_user_type_status_idx
    on public.expenses (user_id, type, status);

create unique index expenses_user_source_notification_uidx
    on public.expenses (user_id, source_notification_id)
    where source_notification_id is not null;

create table public.daily_limits (
    user_id uuid primary key references auth.users (id) on delete cascade,
    amount_cents bigint not null check (amount_cents > 0),
    updated_at timestamptz not null default now()
);

alter table public.profiles enable row level security;
alter table public.expenses enable row level security;
alter table public.daily_limits enable row level security;

grant select, insert, update, delete on public.profiles to authenticated;
grant select, insert, update, delete on public.expenses to authenticated;
grant select, insert, update, delete on public.daily_limits to authenticated;

create policy "Users manage their own profile"
    on public.profiles for all to authenticated
    using (auth.uid() = id)
    with check (auth.uid() = id);

create policy "Users manage their own expenses"
    on public.expenses for all to authenticated
    using (auth.uid() = user_id)
    with check (auth.uid() = user_id);

create policy "Users manage their own daily limit"
    on public.daily_limits for all to authenticated
    using (auth.uid() = user_id)
    with check (auth.uid() = user_id);
