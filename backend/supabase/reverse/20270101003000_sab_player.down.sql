-- Takes SAB Player Pro out again while nobody owns it. Once its developer has claimed it, use private.withdraw_version instead.
-- Its short code stays reserved: codes are never reused.
delete from public.apps where id = '5eed0001-0000-4000-8000-000000000198' and owner_id is null;
