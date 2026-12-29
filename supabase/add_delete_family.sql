create or replace function public.delete_family_group(p_family_id uuid)
returns void
language plpgsql
security definer
set search_path = public as $$
begin
    if not public.is_family_admin(p_family_id) then
        raise exception 'Only the family Admin can delete the family group';
    end if;
    delete from public.families where id = p_family_id;
end;
$$;

drop policy if exists "families_delete_admin" on public.families;
create policy "families_delete_admin" on public.families
    for delete using (public.is_family_admin(id));
