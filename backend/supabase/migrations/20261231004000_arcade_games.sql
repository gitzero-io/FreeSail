-- Twelve browser games the owner asked for on 2026-12-31, as UNCLAIMED listings (owner_id NULL):
-- winners and favorites of Vibe Jam 2025 and 2026, and a few well-known ones.
--
-- They're links to each maker's own site, with nothing to scan, so they go live here. Eight open in
-- the Arcade player: their codes are set here because the website's list PLAYS names them (decision
-- 0030). The other four open in a new tab: WenWare, VibeSail and 2048 don't allow frames, and
-- fly.pieter.com asks whether you're human first.
-- Full Send names no developer, so its web address stands there.

create temporary table new_games on commit drop as
select * from (values
  ('5eed0001-0000-4000-8000-000000000172', '24806', 'A Game About Capybaras Delivering Food', 'leocooout', 'https://capybara-vibejam26.leocoout.dev/', 'capybaras-delivering-food', true, null, null,
   'Deliver food on a scooter through a city run by capybaras. Winner of Vibe Jam 2026. Made for a computer with a mouse and keyboard.'),
  ('5eed0001-0000-4000-8000-000000000173', '31752', 'Tiny Skies', 'Danny Limanseta', 'https://tinyskies.vercel.app/', 'tiny-skies', true, null, null,
   'Cozy exploring in a biplane, on a magic carpet or in a boat around a tiny world. Light the five braziers to save it from the moon. Most Polished at Vibe Jam 2026.'),
  ('5eed0001-0000-4000-8000-000000000174', '40291', 'Messenger', 'Abeto', 'https://messenger.abeto.co/', 'messenger', true, null, null,
   'Run around a small hand-drawn planet and deliver its letters. Other players walk around with you. Not a chat app.'),
  ('5eed0001-0000-4000-8000-000000000175', '52837', 'HALDANE-4', 'Denis Bondare', 'https://haldane4.denisbondare.com/', 'haldane-4', true, null, null,
   'Horror story drawn in text characters: steer a small submarine through the depths of the Southern Ocean. Most Original at Vibe Jam 2026. Best with headphones and a keyboard.'),
  ('5eed0001-0000-4000-8000-000000000176', '60418', 'Eyrie', 'slow chaz', 'https://playeyrie.com/', 'eyrie', true, null, null,
   'Drop from a flying ship and catch spirits, alone or together, with a new run every time. Most Atmospheric at Vibe Jam 2026. Asks for a player name.'),
  ('5eed0001-0000-4000-8000-000000000177', '71563', 'The Great Taxi Assignment', 'Tomáš Bencko', 'https://great-taxi-assignment.netlify.app/', 'great-taxi-assignment', true, null, null,
   'Pick up passengers and drive them through the sunny streets of Vibe City to 80s music. Winner of Vibe Jam 2025. Played with a keyboard.'),
  ('5eed0001-0000-4000-8000-000000000178', '83907', 'Full Send', 'fullsend.game', 'https://fullsend.game/', 'full-send', true, null, null,
   'Racing seen from above on real-looking circuits. Drive time trials, race your friends online and climb the leaderboard. Plays without an account.'),
  ('5eed0001-0000-4000-8000-000000000179', '92640', 'A Dark Room', 'Doublespeak Games', 'https://adarkroom.doublespeakgames.com/', 'a-dark-room', false, true, 'free',
   'Text adventure that starts with a cold, dark room and a fire to light, and grows from there. Open source.'),
  ('5eed0001-0000-4000-8000-000000000180', '28475', 'fly.pieter.com', 'Pieter Levels', 'https://fly.pieter.com/', 'fly-pieter', false, null, null,
   'Flight simulator with everyone in the same sky, made with AI. It went viral in 2025. Shows ads inside the game.'),
  ('5eed0001-0000-4000-8000-000000000181', '36914', 'WenWare', 'underpaid_mom', 'https://wen-ware.com/', 'wenware', false, null, null,
   'Look around a scene from history and guess where and when it was. Third place and Most Played at Vibe Jam 2026.'),
  ('5eed0001-0000-4000-8000-000000000182', '47320', 'VibeSail', 'vibesail.com', 'https://vibesail.com/', 'vibesail', true, null, 'free',
   'Learn to sail, explore real harbors and race a new course every day in 3D. For computers and phones.'),
  ('5eed0001-0000-4000-8000-000000000183', '58169', '2048', 'Gabriele Cirulli', 'https://play2048.co/', '2048', false, null, null,
   'Slide the tiles, join equal numbers and get to 2048. The original by its maker.')
) as v (id, code, name, developer_name, url, picture, banner, open_source, price, description);

-- Skip a game that somebody posted in the meantime.
delete from new_games n using public.apps a where private.link_key(a.source_url) = private.link_key(n.url);

insert into public.apps
  (id, name, description, tags, developer_name, status, source_type, source_url, icon_url, cover_url, category, open_source, price)
select id::uuid, name, description, '{games}', developer_name, 'draft', 'apk_url', url,
       '/storage/v1/object/public/app-images/seed/' || picture || '.webp',
       case when banner then '/storage/v1/object/public/app-images/seed/banners/' || picture || '.webp' end,
       'games', open_source, price
from new_games;

select private.attach_code('app', id::uuid, code, false) from new_games order by id;

insert into public.downloads (app_id, platform, kind, url)
select id::uuid, 'web', 'web', url from new_games;

update public.downloads d set status = 'live' from new_games n where d.app_id = n.id::uuid;
update public.apps a set status = 'live' from new_games n where a.id = n.id::uuid;
