-- Browser extensions get their own section on the website (decision 0034), and the first fifteen.
--
-- Links to the browsers' own stores only: those check what they publish and keep it up to date, and browsers
-- hardly install an extension from anywhere else. Every link came from the project's own site or code and was
-- opened on 2026-12-31: the store shows the same name and publisher.

alter table public.downloads
  add constraint downloads_browser_store check (case platform
    when 'chrome'  then kind = 'store' and url ~ '^https://chromewebstore[.]google[.]com/detail/'
    when 'firefox' then kind = 'store' and url ~ '^https://addons[.]mozilla[.]org/'
    when 'edge'    then kind = 'store' and url ~ '^https://microsoftedge[.]microsoft[.]com/addons/detail/'
    when 'safari'  then kind = 'store' and url ~ '^https://apps[.]apple[.]com/'
    else true end);

-- ---- Fourteen new listings, UNCLAIMED (owner_id NULL). All of them are open source.
create temporary table new_ext on commit drop as
select * from (values
  ('5eed0001-0000-4000-8000-000000000184'::uuid, 'ublock-origin', 'uBlock Origin', 'Raymond Hill', 'https://github.com/gorhill/uBlock', 'privacy', '{privacy}'::text[], 'free', false,
   'Blocks ads, trackers and malware sites without slowing the browser down. The full version, for Firefox and Edge. Chrome only allows uBlock Origin Lite.'),
  ('5eed0001-0000-4000-8000-000000000185'::uuid, 'ublock-origin-lite', 'uBlock Origin Lite', 'Raymond Hill', 'https://github.com/uBlockOrigin/uBOL-home', 'privacy', '{privacy}'::text[], 'free', false,
   'The lighter uBlock Origin: blocks ads and trackers with the rules built into the browser. Has fewer options than the full version.'),
  ('5eed0001-0000-4000-8000-000000000186'::uuid, 'dark-reader', 'Dark Reader', 'Dark Reader Ltd', 'https://github.com/darkreader/darkreader', 'utilities', '{tools}'::text[], null, false,
   'Gives every website a dark theme, with brightness and contrast to your taste. Free for Chrome, Firefox and Edge; the Safari version is paid.'),
  ('5eed0001-0000-4000-8000-000000000187'::uuid, 'sponsorblock', 'SponsorBlock', 'Ajay Ramachandran', 'https://github.com/ajayyy/SponsorBlock', 'utilities', '{tools}'::text[], 'free', false,
   'Skips sponsor messages, intros and reminders to subscribe in YouTube videos. People who watch mark where they are.'),
  ('5eed0001-0000-4000-8000-000000000188'::uuid, 'privacy-badger', 'Privacy Badger', 'Electronic Frontier Foundation', 'https://github.com/EFForg/privacybadger', 'privacy', '{privacy}'::text[], 'free', false,
   'Stops companies from following you from site to site. Made by the EFF, a nonprofit that defends digital rights.'),
  ('5eed0001-0000-4000-8000-000000000189'::uuid, 'return-youtube-dislike', 'Return YouTube Dislike', 'Dmitry Selivanov', 'https://github.com/Anarios/return-youtube-dislike', 'utilities', '{tools}'::text[], 'free', false,
   'Shows the number of dislikes under YouTube videos again. Newer numbers are estimates.'),
  ('5eed0001-0000-4000-8000-000000000190'::uuid, 'violentmonkey', 'Violentmonkey', 'Gerald', 'https://github.com/violentmonkey/violentmonkey', 'utilities', '{tools}'::text[], 'free', false,
   'Runs small scripts that change how websites look and work. Only add scripts from people you trust.'),
  ('5eed0001-0000-4000-8000-000000000191'::uuid, 'stylus', 'Stylus', 'Stylus Team', 'https://github.com/openstyles/stylus', 'utilities', '{tools}'::text[], 'free', false,
   'Changes the look of websites with themes you find online or write yourself.'),
  ('5eed0001-0000-4000-8000-000000000192'::uuid, 'keepassxc-browser', 'KeePassXC-Browser', 'KeePassXC Team', 'https://github.com/keepassxreboot/keepassxc-browser', 'privacy', '{privacy}'::text[], 'free', false,
   'Fills in passwords from KeePassXC, the password manager on your computer. Needs that program.'),
  ('5eed0001-0000-4000-8000-000000000193'::uuid, 'singlefile', 'SingleFile', 'Gildas Lormeau', 'https://github.com/gildas-lormeau/SingleFile', 'utilities', '{tools}'::text[], 'free', false,
   'Saves a complete web page, pictures included, as one file you can open later without internet.'),
  ('5eed0001-0000-4000-8000-000000000194'::uuid, 'vimium', 'Vimium', 'Phil Crosby, Ilya Sukhar', 'https://github.com/philc/vimium', 'utilities', '{tools}'::text[], 'free', false,
   'Browse with the keyboard: follow links, scroll, search and switch tabs without the mouse, with shortcuts like in the Vim editor.'),
  ('5eed0001-0000-4000-8000-000000000195'::uuid, 'consent-o-matic', 'Consent-O-Matic', 'CAVI, Aarhus University', 'https://github.com/cavi-au/Consent-O-Matic', 'privacy', '{privacy}'::text[], 'free', false,
   'Answers cookie pop-ups for you, with the choices you set once. Made by researchers at Aarhus University.'),
  ('5eed0001-0000-4000-8000-000000000196'::uuid, 'proton-pass', 'Proton Pass', 'Proton', 'https://proton.me/pass', 'privacy', '{privacy}'::text[], 'extras', true,
   'Password manager from the makers of Proton Mail. Fills in passwords and hides your email address with aliases. Needs a Proton account.'),
  ('5eed0001-0000-4000-8000-000000000197'::uuid, 'refined-github', 'Refined GitHub', 'Sindre Sorhus and Federico Brigante', 'https://github.com/refined-github/refined-github', 'utilities', '{"developer tools"}'::text[], 'free', false,
   'Makes GitHub simpler and adds dozens of small features to it.')
) as v (id, picture, name, developer_name, source_url, category, tags, price, needs_account, description);

-- Skip one that somebody posted in the meantime.
delete from new_ext n using public.apps a where a.id = n.id or private.link_key(a.source_url) = private.link_key(n.source_url);

insert into public.apps
  (id, name, description, tags, developer_name, status, source_type, source_url, icon_url, category, open_source, price, needs_account)
select id, name, description, tags, developer_name, 'draft', case when source_url like 'https://github.com/%' then 'github' else 'apk_url' end::public.source_type,
       source_url, '/storage/v1/object/public/app-images/seed/ext-' || picture || '.webp', category, true, price, needs_account
from new_ext;

select public.allocate_short_code('app', id) from new_ext order by id;

-- ---- The store links. Bitwarden is on FreeSail already: its extension joins that page.
insert into public.downloads (app_id, platform, kind, url)
select a.id, l.platform::public.platform, 'store', l.url
from (values
  ('5eed0001-0000-4000-8000-000000000184'::uuid, 'firefox', 'https://addons.mozilla.org/firefox/addon/ublock-origin/'),
  ('5eed0001-0000-4000-8000-000000000184'::uuid, 'edge', 'https://microsoftedge.microsoft.com/addons/detail/odfafepnkmbhccpbejgmiehpchacaeak'),
  ('5eed0001-0000-4000-8000-000000000185'::uuid, 'chrome', 'https://chromewebstore.google.com/detail/ddkjiahejlhfcafbddmgiahcphecmpfh'),
  ('5eed0001-0000-4000-8000-000000000185'::uuid, 'firefox', 'https://addons.mozilla.org/firefox/addon/ublock-origin-lite/'),
  ('5eed0001-0000-4000-8000-000000000185'::uuid, 'edge', 'https://microsoftedge.microsoft.com/addons/detail/cimighlppcgcoapaliogpjjdehbnofhn'),
  ('5eed0001-0000-4000-8000-000000000185'::uuid, 'safari', 'https://apps.apple.com/app/id6745342698'),
  ('5eed0001-0000-4000-8000-000000000186'::uuid, 'chrome', 'https://chromewebstore.google.com/detail/eimadpbcbfnmbkopoojfekhnkhdbieeh'),
  ('5eed0001-0000-4000-8000-000000000186'::uuid, 'firefox', 'https://addons.mozilla.org/firefox/addon/darkreader/'),
  ('5eed0001-0000-4000-8000-000000000186'::uuid, 'edge', 'https://microsoftedge.microsoft.com/addons/detail/ifoakfbpdcdoeenechcleahebpibofpc'),
  ('5eed0001-0000-4000-8000-000000000186'::uuid, 'safari', 'https://apps.apple.com/app/id1438243180'),
  ('5eed0001-0000-4000-8000-000000000187'::uuid, 'chrome', 'https://chromewebstore.google.com/detail/mnjggcdmjocbbbhaepdhchncahnbgone'),
  ('5eed0001-0000-4000-8000-000000000187'::uuid, 'firefox', 'https://addons.mozilla.org/firefox/addon/sponsorblock/'),
  ('5eed0001-0000-4000-8000-000000000188'::uuid, 'chrome', 'https://chromewebstore.google.com/detail/pkehgijcmpdhfbdbbnkijodmdjhbjlgp'),
  ('5eed0001-0000-4000-8000-000000000188'::uuid, 'firefox', 'https://addons.mozilla.org/firefox/addon/privacy-badger17/'),
  ('5eed0001-0000-4000-8000-000000000188'::uuid, 'edge', 'https://microsoftedge.microsoft.com/addons/detail/mkejgcgkdlddbggjhhflekkondicpnop'),
  ('5eed0001-0000-4000-8000-000000000189'::uuid, 'chrome', 'https://chromewebstore.google.com/detail/gebbhagfogifgggkldgodflihgfeippi'),
  ('5eed0001-0000-4000-8000-000000000189'::uuid, 'firefox', 'https://addons.mozilla.org/firefox/addon/return-youtube-dislikes/'),
  ('5eed0001-0000-4000-8000-000000000190'::uuid, 'chrome', 'https://chromewebstore.google.com/detail/jinjaccalgkegednnccohejagnlnfdag'),
  ('5eed0001-0000-4000-8000-000000000190'::uuid, 'firefox', 'https://addons.mozilla.org/firefox/addon/violentmonkey/'),
  ('5eed0001-0000-4000-8000-000000000190'::uuid, 'edge', 'https://microsoftedge.microsoft.com/addons/detail/eeagobfjdenkkddmbclomhiblgggliao'),
  ('5eed0001-0000-4000-8000-000000000191'::uuid, 'chrome', 'https://chromewebstore.google.com/detail/clngdbkpkpeebahjckkjfobafhncgmne'),
  ('5eed0001-0000-4000-8000-000000000191'::uuid, 'firefox', 'https://addons.mozilla.org/firefox/addon/styl-us/'),
  ('5eed0001-0000-4000-8000-000000000192'::uuid, 'chrome', 'https://chromewebstore.google.com/detail/oboonakemofpalcgghocfoadofidjkkk'),
  ('5eed0001-0000-4000-8000-000000000192'::uuid, 'firefox', 'https://addons.mozilla.org/firefox/addon/keepassxc-browser/'),
  ('5eed0001-0000-4000-8000-000000000192'::uuid, 'edge', 'https://microsoftedge.microsoft.com/addons/detail/pdffhmdngciaglkoonimfcmckehcpafo'),
  ('5eed0001-0000-4000-8000-000000000193'::uuid, 'chrome', 'https://chromewebstore.google.com/detail/mpiodijhokgodhhofbcjdecpffjipkle'),
  ('5eed0001-0000-4000-8000-000000000193'::uuid, 'firefox', 'https://addons.mozilla.org/firefox/addon/single-file/'),
  ('5eed0001-0000-4000-8000-000000000193'::uuid, 'edge', 'https://microsoftedge.microsoft.com/addons/detail/efnbkdcfmcmnhlkaijjjmhjjgladedno'),
  ('5eed0001-0000-4000-8000-000000000193'::uuid, 'safari', 'https://apps.apple.com/app/id6444322545'),
  ('5eed0001-0000-4000-8000-000000000194'::uuid, 'chrome', 'https://chromewebstore.google.com/detail/dbepggeogbaibhgnhhndojpepiihcmeb'),
  ('5eed0001-0000-4000-8000-000000000194'::uuid, 'firefox', 'https://addons.mozilla.org/firefox/addon/vimium-ff/'),
  ('5eed0001-0000-4000-8000-000000000194'::uuid, 'edge', 'https://microsoftedge.microsoft.com/addons/detail/djmieaghokpkpjfbpelnlkfgfjapaopa'),
  ('5eed0001-0000-4000-8000-000000000195'::uuid, 'chrome', 'https://chromewebstore.google.com/detail/mdjildafknihdffpkfmmpnpoiajfjnjd'),
  ('5eed0001-0000-4000-8000-000000000195'::uuid, 'firefox', 'https://addons.mozilla.org/firefox/addon/consent-o-matic/'),
  ('5eed0001-0000-4000-8000-000000000195'::uuid, 'edge', 'https://microsoftedge.microsoft.com/addons/detail/eflcfflijdiekjkegjghbchoncjhfkda'),
  ('5eed0001-0000-4000-8000-000000000195'::uuid, 'safari', 'https://apps.apple.com/app/id1606897889'),
  ('5eed0001-0000-4000-8000-000000000196'::uuid, 'chrome', 'https://chromewebstore.google.com/detail/ghmbeldphafepmbegfdlkpapadhbakde'),
  ('5eed0001-0000-4000-8000-000000000196'::uuid, 'firefox', 'https://addons.mozilla.org/firefox/addon/proton-pass/'),
  ('5eed0001-0000-4000-8000-000000000197'::uuid, 'chrome', 'https://chromewebstore.google.com/detail/hlepfoohegkhhmjieoechaddaejaokhf'),
  ('5eed0001-0000-4000-8000-000000000197'::uuid, 'firefox', 'https://addons.mozilla.org/firefox/addon/refined-github-/'),
  ('5eed0001-0000-4000-8000-000000000197'::uuid, 'safari', 'https://apps.apple.com/app/id1519867270'),
  ('5eed0001-0000-4000-8000-000000000115'::uuid, 'chrome', 'https://chromewebstore.google.com/detail/nngceckbapebfimnlniiiahkandclblb'),
  ('5eed0001-0000-4000-8000-000000000115'::uuid, 'firefox', 'https://addons.mozilla.org/firefox/addon/bitwarden-password-manager/'),
  ('5eed0001-0000-4000-8000-000000000115'::uuid, 'edge', 'https://microsoftedge.microsoft.com/addons/detail/jbkfoedolllekgbhcbcoahefnbanhhlh')
) as l (app_id, platform, url)
join public.apps a on a.id = l.app_id
where a.id in (select id from new_ext) or a.package_name = 'com.x8bit.bitwarden';

update public.downloads d set status = 'live'
where d.platform in ('chrome', 'firefox', 'edge', 'safari') and d.status = 'draft' and d.kind = 'store'
  and (d.app_id in (select id from new_ext) or d.app_id = '5eed0001-0000-4000-8000-000000000115');
update public.apps a set status = 'live' from new_ext n where a.id = n.id;
