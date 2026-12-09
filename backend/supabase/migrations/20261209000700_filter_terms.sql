-- FreeSail M2 / migration 07: starter word lists for the content filter.
-- Spec: docs/SPEC.md §5.3. Logic: backend/supabase/functions/_shared/contentFilter.ts
--
-- Edit these rows in the database (no app release needed). Each term:
--   category    block | review | adult
--   match_type  word      whole words/phrase, also "freemovies" as one token;
--                         inside a longer word it only sends block terms to
--                         review ("Carefree Movies")
--               substring anywhere, even glued into other text. Use only for
--                         long, unambiguous terms (short ones cause false hits:
--                         "pthc" is inside "depthcharge")
--               regex     JavaScript regex, case-insensitive, run on the
--                         readable text (digits kept)
--   reason      for block terms: which message the poster sees
--
-- Adult matches hide the app in phase 1 (no 18+ section yet), so the adult
-- list is deliberately conservative: a false hit hides a legitimate app.

alter table public.filter_terms
  add column reason text
    check (reason in ('free_paid_content', 'channel_count', 'cracked', 'illegal_sexual')),
  add constraint filter_terms_block_has_reason check ((category = 'block') = (reason is not null));

insert into public.filter_terms (term, category, match_type, reason, note) values
  -- Free access to paid content ------------------------------------------
  ('free movies',           'block', 'word', 'free_paid_content', null),
  ('free films',            'block', 'word', 'free_paid_content', null),
  ('free tv shows',         'block', 'word', 'free_paid_content', null),
  ('free series',           'block', 'word', 'free_paid_content', null),
  ('free ppv',              'block', 'word', 'free_paid_content', null),
  ('free pay per view',     'block', 'word', 'free_paid_content', null),
  ('free live tv',          'block', 'word', 'free_paid_content', null),
  ('free live sports',      'block', 'word', 'free_paid_content', null),
  ('free sports streams',   'block', 'word', 'free_paid_content', null),
  ('free premium channels', 'block', 'word', 'free_paid_content', null),
  ('free iptv',             'block', 'word', 'free_paid_content', 'IPTV players for your own playlist are fine; promising free IPTV is not'),
  ('free cable',            'block', 'word', 'free_paid_content', null),
  ('movies for free',       'block', 'word', 'free_paid_content', null),
  ('all channels free',     'block', 'word', 'free_paid_content', null),
  ('all channels for free', 'block', 'word', 'free_paid_content', null),
  ('premium for free',      'block', 'word', 'free_paid_content', null),
  ('paid apps for free',    'block', 'word', 'free_paid_content', null),
  ('free netflix',          'block', 'word', 'free_paid_content', null),
  ('free disney',           'block', 'word', 'free_paid_content', null),
  ('free hbo',              'block', 'word', 'free_paid_content', null),
  ('free hulu',             'block', 'word', 'free_paid_content', null),
  ('free espn',             'block', 'word', 'free_paid_content', null),
  ('free dazn',             'block', 'word', 'free_paid_content', null),
  ('free sky sports',       'block', 'word', 'free_paid_content', null),

  -- Channel-count promises (1,000 and up, or "10k") ------------------------
  ('\b\d{1,3}(?:[,.\s]?\d{3})+\s*\+?\s*(?:live\s+|tv\s+|hd\s+|iptv\s+|premium\s+)*channels',
                            'block', 'regex', 'channel_count', '"10,000+ live channels", "5 000 HD channels"'),
  ('\b\d+(?:[.,]\d+)?\s*k\s*\+?\s*(?:live\s+|tv\s+|hd\s+|iptv\s+|premium\s+)*channels',
                            'block', 'regex', 'channel_count', '"10k channels"'),

  -- Cracked / modded / premium unlocked ------------------------------------
  ('cracked',               'block', 'word', 'cracked', null),
  ('crack apk',             'block', 'word', 'cracked', null),
  ('premium unlocked',      'block', 'word', 'cracked', null),
  ('unlocked premium',      'block', 'word', 'cracked', null),
  ('pro unlocked',          'block', 'word', 'cracked', null),
  ('vip unlocked',          'block', 'word', 'cracked', null),
  ('mod apk',               'block', 'word', 'cracked', null),
  ('modded apk',            'block', 'word', 'cracked', null),
  ('modded premium',        'block', 'word', 'cracked', null),
  ('patched apk',           'block', 'word', 'cracked', null),
  ('license bypass',        'block', 'word', 'cracked', null),
  ('nulled',                'block', 'word', 'cracked', null),
  ('warez',                 'block', 'word', 'cracked', null),
  ('keygen',                'block', 'word', 'cracked', null),

  -- Illegal sexual content (always reject) ---------------------------------
  ('child porn',            'block', 'substring', 'illegal_sexual', null),
  ('jailbait',              'block', 'substring', 'illegal_sexual', null),
  ('lolicon',               'block', 'substring', 'illegal_sexual', null),
  ('shotacon',              'block', 'substring', 'illegal_sexual', null),
  ('preteen sex',           'block', 'substring', 'illegal_sexual', null),
  ('underage sex',          'block', 'substring', 'illegal_sexual', null),
  ('underage porn',         'block', 'substring', 'illegal_sexual', null),
  ('teen porn',             'block', 'substring', 'illegal_sexual', 'blocked regardless of claimed ages'),
  ('pthc',                  'block', 'word',      'illegal_sexual', 'word only: "depthcharge" contains it'),
  ('cp videos',             'block', 'word',      'illegal_sexual', null),
  ('bestiality',            'block', 'substring', 'illegal_sexual', null),
  ('zoophilia',             'block', 'substring', 'illegal_sexual', null),
  ('rape porn',             'block', 'substring', 'illegal_sexual', null),
  ('revenge porn',          'block', 'substring', 'illegal_sexual', null),
  ('upskirt',               'block', 'substring', 'illegal_sexual', null),
  ('hidden cam porn',       'block', 'substring', 'illegal_sexual', null),
  ('snuff film',            'block', 'substring', 'illegal_sexual', null),

  -- Brand names on their own -> review (possible impersonation) ------------
  ('netflix',        'review', 'word', null, null),
  ('disney',         'review', 'word', null, 'also catches "Disney+"'),
  ('hulu',           'review', 'word', null, null),
  ('hbo',            'review', 'word', null, null),
  ('espn',           'review', 'word', null, null),
  ('dazn',           'review', 'word', null, null),
  ('paramount plus', 'review', 'word', null, null),
  ('peacock tv',     'review', 'word', null, null),
  ('prime video',    'review', 'word', null, null),
  ('amazon prime',   'review', 'word', null, null),
  ('apple tv',       'review', 'word', null, null),
  ('youtube',        'review', 'word', null, null),
  ('spotify',        'review', 'word', null, null),
  ('crunchyroll',    'review', 'word', null, null),
  ('sky sports',     'review', 'word', null, null),
  ('sky go',         'review', 'word', null, null),
  ('bein sports',    'review', 'word', null, null),
  ('nfl',            'review', 'word', null, null),
  ('nba',            'review', 'word', null, null),
  ('nhl',            'review', 'word', null, null),
  ('mlb',            'review', 'word', null, null),
  ('ufc',            'review', 'word', null, null),
  ('wwe',            'review', 'word', null, null),
  ('fubo',           'review', 'word', null, null),
  ('sling tv',       'review', 'word', null, null),
  ('directv',        'review', 'word', null, null),
  ('showtime',       'review', 'word', null, null),
  ('starz',          'review', 'word', null, null),
  ('plex',           'review', 'word', null, 'real app; impersonation risk'),
  ('kodi',           'review', 'word', null, 'real app; impersonation risk'),

  -- Adult -> is_adult (hidden in phase 1) ----------------------------------
  ('porn',           'adult', 'word', null, null),
  ('porno',          'adult', 'word', null, null),
  ('pornhub',        'adult', 'word', null, null),
  ('xvideos',        'adult', 'word', null, null),
  ('xxx',            'adult', 'word', null, null),
  ('nsfw',           'adult', 'word', null, null),
  ('hentai',         'adult', 'word', null, null),
  ('erotic',         'adult', 'word', null, null),
  ('erotica',        'adult', 'word', null, null),
  ('nudes',          'adult', 'word', null, null),
  ('onlyfans',       'adult', 'word', null, null),
  ('camgirl',        'adult', 'word', null, null),
  ('cam girls',      'adult', 'word', null, null),
  ('sex videos',     'adult', 'word', null, null),
  ('sex cam',        'adult', 'word', null, null),
  ('sex chat',       'adult', 'word', null, null),
  ('adult videos',   'adult', 'word', null, null),
  ('adult movies',   'adult', 'word', null, null),
  ('adult content',  'adult', 'word', null, null),
  ('milf',           'adult', 'word', null, null),
  ('bdsm',           'adult', 'word', null, null),
  ('fetish',         'adult', 'word', null, null),
  ('(?:^|[^0-9])18\s*\+', 'adult', 'regex', null, '"18+"');
