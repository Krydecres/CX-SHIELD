-- Migration: n3_e7_3_rbac
-- Jira: SCRUM-273 – [E7.3] Phân quyền vai trò và nhân sự
-- Description:
--   1. Enforce ACTIVE status and non-deleted membership in private.has_business_role()
--      and private.has_branch_access() so INACTIVE/soft-deleted staff lose RLS access.
--   2. Update users_select_self_or_colleague policy to use private.has_business_role()
--      so INACTIVE/soft-deleted users cannot query colleague profiles.
--   3. Add trigger public.prevent_last_owner_loss() on public.memberships to prevent
--      deactivating, demoting, soft-deleting, or deleting the last active OWNER
--      (serialized with FOR UPDATE on public.businesses to prevent race conditions).

CREATE OR REPLACE FUNCTION private.has_business_role(
  p_business_id uuid,
  p_roles text[] DEFAULT NULL::text[]
)
RETURNS boolean
LANGUAGE plpgsql
STABLE
SECURITY DEFINER
SET search_path TO ''
AS $function$
begin
  if to_regclass('public.memberships') is null or to_regclass('public.roles') is null then
    return false;
  end if;

  return exists (
    select 1
    from public.memberships m
    join public.roles r on r.id = m.role_id
    where m.user_id = (select auth.uid())
      and m.business_id = p_business_id
      and m.status = 'ACTIVE'
      and m.deleted_at is null
      and (p_roles is null or r.name::text = any (p_roles))
  );
end;
$function$;

CREATE OR REPLACE FUNCTION private.has_branch_access(
  p_branch_id uuid,
  p_roles text[] DEFAULT NULL::text[]
)
RETURNS boolean
LANGUAGE plpgsql
STABLE
SECURITY DEFINER
SET search_path TO ''
AS $function$
begin
  if to_regclass('public.memberships') is null
     or to_regclass('public.roles') is null
     or to_regclass('public.branches') is null
     or to_regclass('public.branch_access') is null then
    return false;
  end if;

  return exists (
    select 1
    from public.branches b
    join public.memberships m on m.business_id = b.business_id
    join public.roles r on r.id = m.role_id
    where b.id = p_branch_id
      and m.user_id = (select auth.uid())
      and m.status = 'ACTIVE'
      and m.deleted_at is null
      and (p_roles is null or r.name::text = any (p_roles))
      and (
        r.name::text = 'OWNER'
        or exists (
          select 1
          from public.branch_access ba
          where ba.membership_id = m.id
            and ba.branch_id = b.id
        )
      )
  );
end;
$function$;

DROP POLICY IF EXISTS users_select_self_or_colleague ON public.users;
CREATE POLICY users_select_self_or_colleague
  ON public.users
  FOR SELECT
  TO authenticated
  USING (
    id = (select auth.uid())
    OR EXISTS (
      SELECT 1
      FROM public.memberships m2
      WHERE m2.user_id = users.id
        AND private.has_business_role(m2.business_id)
    )
  );

CREATE OR REPLACE FUNCTION public.prevent_last_owner_loss()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path TO ''
AS $function$
declare
  v_old_role_name text;
  v_new_role_name text;
  v_loses_owner boolean := false;
  v_remaining_owners integer := 0;
begin
  if old.status <> 'ACTIVE' or old.deleted_at is not null then
    return case when tg_op = 'DELETE' then old else new end;
  end if;

  select r.name::text
  into v_old_role_name
  from public.roles r
  where r.id = old.role_id;

  if v_old_role_name is distinct from 'OWNER' then
    return case when tg_op = 'DELETE' then old else new end;
  end if;

  if tg_op = 'DELETE' then
    v_loses_owner := true;
  else
    if new.status is distinct from 'ACTIVE'
       or new.deleted_at is not null
       or new.business_id is distinct from old.business_id then
      v_loses_owner := true;
    elsif new.role_id is distinct from old.role_id then
      select r.name::text
      into v_new_role_name
      from public.roles r
      where r.id = new.role_id;

      if v_new_role_name is distinct from 'OWNER' then
        v_loses_owner := true;
      end if;
    end if;
  end if;

  if not v_loses_owner then
    return case when tg_op = 'DELETE' then old else new end;
  end if;

  -- Serialize concurrent membership changes for the same business.
  -- If the parent business row no longer exists (e.g. cascade delete of business), allow deletion.
  perform 1
  from public.businesses b
  where b.id = old.business_id
  for update;

  if not found then
    return case when tg_op = 'DELETE' then old else new end;
  end if;

  select count(*)
  into v_remaining_owners
  from public.memberships m
  join public.roles r on r.id = m.role_id
  where m.business_id = old.business_id
    and m.id <> old.id
    and m.status = 'ACTIVE'
    and m.deleted_at is null
    and r.name::text = 'OWNER';

  if v_remaining_owners = 0 then
    raise exception 'LAST_OWNER_REQUIRED: Không thể vô hiệu hóa, xóa hoặc hạ quyền Chủ cơ sở cuối cùng.'
      using errcode = 'P0001';
  end if;

  return case when tg_op = 'DELETE' then old else new end;
end;
$function$;

REVOKE ALL ON FUNCTION public.prevent_last_owner_loss() FROM PUBLIC;

DROP TRIGGER IF EXISTS trg_memberships_prevent_last_owner_loss ON public.memberships;
CREATE TRIGGER trg_memberships_prevent_last_owner_loss
  BEFORE UPDATE OR DELETE ON public.memberships
  FOR EACH ROW
  EXECUTE FUNCTION public.prevent_last_owner_loss();

CREATE OR REPLACE FUNCTION public.upsert_staff_membership(
  p_business_id uuid,
  p_membership_id uuid,
  p_user_id uuid,
  p_role_id uuid,
  p_status text,
  p_staff_code text DEFAULT NULL,
  p_branch_ids uuid[] DEFAULT '{}'::uuid[],
  p_replace_branches boolean DEFAULT true
)
RETURNS uuid
LANGUAGE plpgsql
SECURITY INVOKER
SET search_path TO ''
AS $function$
declare
  v_role_name text;
  v_membership_id uuid;
  v_branch_count integer;
  v_valid_branch_count integer;
begin
  if not private.has_business_role(p_business_id, array['OWNER']) then
    raise exception 'FORBIDDEN: Chỉ Chủ cơ sở được phép phân quyền và quản lý nhân sự.'
      using errcode = '42501';
  end if;

  if p_status not in ('ACTIVE', 'INACTIVE') then
    raise exception 'INVALID_STATUS: Trạng thái nhân sự chỉ chấp nhận ACTIVE hoặc INACTIVE.'
      using errcode = '22023';
  end if;

  select r.name::text
  into v_role_name
  from public.roles r
  where r.id = p_role_id
    and r.business_id = p_business_id;

  if v_role_name is null then
    raise exception 'INVALID_ROLE: Vai trò không hợp lệ trong cơ sở.'
      using errcode = '22023';
  end if;

  if p_membership_id is null then
    if p_user_id is null then
      raise exception 'USER_REQUIRED: Thiếu thông tin tài khoản nhân sự.'
        using errcode = '22023';
    end if;

    insert into public.memberships (
      business_id,
      user_id,
      role_id,
      staff_code,
      status
    )
    values (
      p_business_id,
      p_user_id,
      p_role_id,
      p_staff_code,
      p_status
    )
    returning id into v_membership_id;
  else
    update public.memberships
    set role_id = p_role_id,
        staff_code = p_staff_code,
        status = p_status,
        deleted_at = null
    where id = p_membership_id
      and business_id = p_business_id
    returning id into v_membership_id;

    if v_membership_id is null then
      raise exception 'STAFF_NOT_FOUND: Không tìm thấy nhân sự trong cơ sở.'
        using errcode = 'P0002';
    end if;
  end if;

  if p_replace_branches and p_status = 'ACTIVE' then
    delete from public.branch_access
    where membership_id = v_membership_id;

    if v_role_name <> 'OWNER' then
      v_branch_count := coalesce(array_length(p_branch_ids, 1), 0);
      if v_branch_count = 0 then
        raise exception 'BRANCH_REQUIRED: Vui lòng chọn ít nhất một chi nhánh cho vai trò này.'
          using errcode = '22023';
      end if;

      select count(distinct b.id)
      into v_valid_branch_count
      from public.branches b
      where b.business_id = p_business_id
        and b.deleted_at is null
        and b.id = any (p_branch_ids);

      if v_valid_branch_count <> (select count(distinct x) from unnest(p_branch_ids) as x) then
        raise exception 'INVALID_BRANCH: Chi nhánh được gán không tồn tại hoặc không thuộc cơ sở.'
          using errcode = '22023';
      end if;

      insert into public.branch_access (membership_id, branch_id)
      select v_membership_id, distinct_branch_id
      from (select distinct unnest(p_branch_ids) as distinct_branch_id) t;
    end if;
  end if;

  return v_membership_id;
end;
$function$;

REVOKE ALL ON FUNCTION public.upsert_staff_membership(uuid, uuid, uuid, uuid, text, text, uuid[], boolean) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.upsert_staff_membership(uuid, uuid, uuid, uuid, text, text, uuid[], boolean) TO authenticated;
