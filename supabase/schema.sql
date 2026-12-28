-- =============================================================================
-- FamShare — Supabase Postgres Schema, Security RPCs & Row-Level Security (RLS)
-- Free Tier compatible (no Edge Functions, no Storage, no Credit Card required)
-- Run this entire script once in: Supabase Dashboard -> SQL Editor -> New Query
-- =============================================================================

create extension if not exists pgcrypto;

-- 1. Tables -------------------------------------------------------------------

create table if not exists public.families (
    id uuid primary key default gen_random_uuid(),
    name text not null check (char_length(name) between 1 and 60),
    created_by uuid not null references auth.users(id) on delete cascade,
    created_at timestamptz not null default now()
);

create table if not exists public.family_members (
    family_id uuid not null references public.families(id) on delete cascade,
    user_id uuid not null references auth.users(id) on delete cascade,
    name text not null check (char_length(name) between 1 and 60),
    role text not null check (role in ('admin', 'member')),
    is_child boolean not null default false,
    photo_url text,
    sharing boolean not null default true,
    history_visible boolean not null default true,
    joined_at timestamptz not null default now(),
    primary key (family_id, user_id)
);

create index if not exists idx_family_members_user on public.family_members(user_id);

create table if not exists public.invites (
    code text primary key,
    family_id uuid not null references public.families(id) on delete cascade,
    family_name text not null,
    created_by uuid not null references auth.users(id) on delete cascade,
    expires_at timestamptz not null
);

create index if not exists idx_invites_family on public.invites(family_id);

create table if not exists public.live_locations (
    family_id uuid not null references public.families(id) on delete cascade,
    user_id uuid not null references auth.users(id) on delete cascade,
    lat double precision not null check (lat between -90 and 90),
    lng double precision not null check (lng between -180 and 180),
    speed double precision not null default 0 check (speed >= 0),
    bearing double precision not null default 0,
    battery integer not null default 100 check (battery between 0 and 100),
    recorded_at timestamptz not null default now(),
    status text not null default 'live',
    primary key (family_id, user_id)
);

create table if not exists public.location_history (
    id uuid primary key default gen_random_uuid(),
    family_id uuid not null references public.families(id) on delete cascade,
    user_id uuid not null references auth.users(id) on delete cascade,
    date_iso text not null,
    lat double precision not null check (lat between -90 and 90),
    lng double precision not null check (lng between -180 and 180),
    speed double precision not null default 0 check (speed >= 0),
    bearing double precision not null default 0,
    battery integer not null default 100 check (battery between 0 and 100),
    recorded_at timestamptz not null default now()
);

create index if not exists idx_history_family_user_date
    on public.location_history(family_id, user_id, date_iso, recorded_at);

-- 2. Security Helper Functions ------------------------------------------------

create or replace function public.is_family_member(p_family_id uuid)
returns boolean
language sql
security definer
set search_path = public
as $$
    select exists (
        select 1 from public.family_members
        where family_id = p_family_id and user_id = auth.uid()
    );
$$;

create or replace function public.is_family_admin(p_family_id uuid)
returns boolean
language sql
security definer
set search_path = public
as $$
    select exists (
        select 1 from public.family_members
        where family_id = p_family_id and user_id = auth.uid() and role = 'admin'
    );
$$;

-- 3. Atomic RPCs (Create Family, Join via Unexpired Invite, Refresh Invite) ---

create or replace function public.generate_short_code()
returns text
language plpgsql
as $$
declare
    chars text := 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
    result text := '';
    i int;
begin
    for i in 1..6 loop
        result := result || substr(chars, 1 + floor(random() * length(chars))::int, 1);
    end loop;
    return result;
end;
$$;

create or replace function public.create_family_group(
    p_family_name text,
    p_admin_name text,
    p_photo_url text default null
)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
    v_uid uuid := auth.uid();
    v_family_id uuid;
    v_code text;
    v_expires timestamptz := now() + interval '10 minutes';
begin
    if v_uid is null then
        raise exception 'Not authenticated';
    end if;

    insert into public.families (name, created_by)
    values (trim(p_family_name), v_uid)
    returning id into v_family_id;

    insert into public.family_members (family_id, user_id, name, role, is_child, photo_url, sharing, history_visible)
    values (v_family_id, v_uid, coalesce(nullif(trim(p_admin_name), ''), 'Family Admin'), 'admin', false, p_photo_url, true, true);

    v_code := public.generate_short_code();
    insert into public.invites (code, family_id, family_name, created_by, expires_at)
    values (v_code, v_family_id, trim(p_family_name), v_uid, v_expires);

    return jsonb_build_object(
        'family_id', v_family_id,
        'family_name', trim(p_family_name),
        'invite_code', v_code,
        'expires_at_ms', (extract(epoch from v_expires) * 1000)::bigint
    );
end;
$$;

create or replace function public.regenerate_invite_code(p_family_id uuid)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
    v_uid uuid := auth.uid();
    v_family_name text;
    v_code text;
    v_expires timestamptz := now() + interval '10 minutes';
begin
    if not public.is_family_admin(p_family_id) then
        raise exception 'Only the family Admin can generate invite codes';
    end if;

    select name into v_family_name from public.families where id = p_family_id;
    delete from public.invites where family_id = p_family_id and expires_at <= now();

    v_code := public.generate_short_code();
    insert into public.invites (code, family_id, family_name, created_by, expires_at)
    values (v_code, p_family_id, v_family_name, v_uid, v_expires);

    return jsonb_build_object(
        'code', v_code,
        'family_id', p_family_id,
        'family_name', v_family_name,
        'expires_at_ms', (extract(epoch from v_expires) * 1000)::bigint
    );
end;
$$;

create or replace function public.join_family_with_invite(
    p_code text,
    p_member_name text,
    p_photo_url text default null,
    p_is_child boolean default false
)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
    v_uid uuid := auth.uid();
    v_clean_code text := upper(regexp_replace(coalesce(p_code, ''), '[^A-Za-z0-9]', '', 'g'));
    v_invite record;
begin
    if v_uid is null then
        raise exception 'Not authenticated';
    end if;

    select family_id, family_name, expires_at
    into v_invite
    from public.invites
    where code = v_clean_code;

    if not found or v_invite.expires_at <= now() then
        raise exception 'This invite QR code has expired or is invalid. Ask your family Admin for a fresh QR code.';
    end if;

    insert into public.family_members (family_id, user_id, name, role, is_child, photo_url, sharing, history_visible)
    values (
        v_invite.family_id,
        v_uid,
        coalesce(nullif(trim(p_member_name), ''), case when p_is_child then 'Child' else 'Family Member' end),
        'member',
        p_is_child,
        p_photo_url,
        true,
        true
    )
    on conflict (family_id, user_id) do update
    set name = excluded.name,
        is_child = excluded.is_child,
        sharing = true;

    return jsonb_build_object(
        'family_id', v_invite.family_id,
        'family_name', v_invite.family_name
    );
end;
$$;

create or replace function public.delete_family_group(p_family_id uuid)
returns void
language plpgsql
security definer
set search_path = public
as $$
begin
    if not public.is_family_admin(p_family_id) then
        raise exception 'Only the family Admin can delete the family group';
    end if;

    delete from public.families where id = p_family_id;
end;
$$;

-- 4. Row-Level Security (RLS) Policies ----------------------------------------

alter table public.families enable row level security;
alter table public.family_members enable row level security;
alter table public.invites enable row level security;
alter table public.live_locations enable row level security;
alter table public.location_history enable row level security;

-- families: only family members can read; only Admin can delete
drop policy if exists "families_select_members" on public.families;
create policy "families_select_members" on public.families
    for select using (public.is_family_member(id));

drop policy if exists "families_delete_admin" on public.families;
create policy "families_delete_admin" on public.families
    for delete using (public.is_family_admin(id));

-- family_members: members read their family; users update own privacy flags without changing role; Admin removes members or user leaves
drop policy if exists "members_select_family" on public.family_members;
create policy "members_select_family" on public.family_members
    for select using (user_id = auth.uid() or public.is_family_member(family_id));

drop policy if exists "members_update_self" on public.family_members;
create policy "members_update_self" on public.family_members
    for update
    using (user_id = auth.uid())
    with check (
        user_id = auth.uid()
        and role = (select fm.role from public.family_members fm where fm.family_id = family_members.family_id and fm.user_id = auth.uid())
    );

drop policy if exists "members_delete_self_or_admin" on public.family_members;
create policy "members_delete_self_or_admin" on public.family_members
    for delete using (user_id = auth.uid() or public.is_family_admin(family_id));

-- invites: only Admin can read/manage invites directly (joining uses join_family_with_invite RPC)
drop policy if exists "invites_admin_only" on public.invites;
create policy "invites_admin_only" on public.invites
    for all using (public.is_family_admin(family_id))
    with check (public.is_family_admin(family_id));

-- live_locations: family members read; each user writes only their own location
drop policy if exists "live_select_family" on public.live_locations;
create policy "live_select_family" on public.live_locations
    for select using (public.is_family_member(family_id));

drop policy if exists "live_write_self" on public.live_locations;
create policy "live_write_self" on public.live_locations
    for insert with check (user_id = auth.uid() and public.is_family_member(family_id));

drop policy if exists "live_update_self" on public.live_locations;
create policy "live_update_self" on public.live_locations
    for update using (user_id = auth.uid() and public.is_family_member(family_id))
    with check (user_id = auth.uid() and public.is_family_member(family_id));

drop policy if exists "live_delete_self_or_admin" on public.live_locations;
create policy "live_delete_self_or_admin" on public.live_locations
    for delete using (user_id = auth.uid() or public.is_family_admin(family_id));

-- location_history: readable by others ONLY if owner has history_visible = true; each user writes/deletes own 30-day history
drop policy if exists "history_select_respecting_visibility" on public.location_history;
create policy "history_select_respecting_visibility" on public.location_history
    for select using (
        public.is_family_member(family_id)
        and (
            user_id = auth.uid()
            or exists (
                select 1 from public.family_members fm
                where fm.family_id = location_history.family_id
                  and fm.user_id = location_history.user_id
                  and fm.history_visible = true
            )
        )
    );

drop policy if exists "history_insert_self" on public.location_history;
create policy "history_insert_self" on public.location_history
    for insert with check (user_id = auth.uid() and public.is_family_member(family_id));

drop policy if exists "history_delete_self" on public.location_history;
create policy "history_delete_self" on public.location_history
    for delete using (user_id = auth.uid());

-- 5. Enable Supabase Realtime for live roster & location updates --------------

do $$
begin
    if not exists (
        select 1 from pg_publication_tables
        where pubname = 'supabase_realtime' and schemaname = 'public' and tablename = 'family_members'
    ) then
        alter publication supabase_realtime add table public.family_members;
    end if;

    if not exists (
        select 1 from pg_publication_tables
        where pubname = 'supabase_realtime' and schemaname = 'public' and tablename = 'live_locations'
    ) then
        alter publication supabase_realtime add table public.live_locations;
    end if;
end $$;
