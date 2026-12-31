-- Undo 20261231005000: back to the older versions. Their links no longer serve those files, so installs fail again.
-- For one bad version use private.withdraw_version(id, reason) instead.
begin;
update public.versions set status = 'review'
where status = 'live' and file_sha256 in (
  '5b5f43c35cd397795de4b5195bdc015d48ba1325bd1c4591b1fa0b582c79ae27',
  'c6d3ee9ae28e47a2abe1575fe5696aa1ab9f055ecd815bb2927574b7ff7e572c',
  'cf19e4831e261152702ff21a55626dba4f9afe38f5c8b11c8325bb590d2611c4');
commit;
