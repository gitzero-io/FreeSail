-- Browsers are systems too (decision 0034). On its own: a new enum value can't be used in the transaction that adds it.
alter type public.platform add value if not exists 'chrome';
alter type public.platform add value if not exists 'firefox';
alter type public.platform add value if not exists 'edge';
alter type public.platform add value if not exists 'safari';
