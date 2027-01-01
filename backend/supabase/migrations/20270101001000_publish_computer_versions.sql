-- Publish the computer versions that were scanned clean (added as drafts by 20261229010000 and 20261231001000).
--
-- 132 files for Windows, Mac and Linux: 62 for 24 projects that were still hidden, 70 for 22 apps already listed for
-- Android. VirusTotal had nothing against any of them (production scan job, 2026-12-30 to 2027-01-01), and on
-- 2027-01-01 every address still served a file of exactly the scanned size.
--
-- Left out, because engines object to them:
--   all files of 7-Zip, Rufus (1 engine each) and Heroic Games Launcher (2 to 5), so these three stay hidden;
--   the Windows files of Bitwarden, Obsidian, Pano Scrobbler and Zed, and the Mac file of Stream Goat (1 each).
--
-- Named by fingerprint, and only with a clean scan at this moment (two, an hour apart, for a file new to VirusTotal), so
-- a fresh database, where nothing is scanned yet, stays as it was.

create temporary table publish (file_sha256 text primary key) on commit drop;
insert into publish values
  ('961b20790f26f1f82bd33fb8250071dd9ed4b718bbf110a45c7163a2996cdda0'),  -- Anki, macos arm64 dmg
  ('eea84c40d4c6067fcec29830d45f2c9524b2214e520c982994c5e1e79b08e553'),  -- Anki, macos x64 dmg
  ('198418d3356e232533d7bb80c3881fb1b82c20bffc1abe26afcadc17eb5f08d8'),  -- Anki, windows x64 msi
  ('a5f8787aa13cdb500a60fc013403b986776876b960cca962bc6e7fff066172f3'),  -- Audacity, linux x64 appimage
  ('73f1090b7dde6ff181c994af50dd927ea118cf9525b129133a2ae82e79a506a3'),  -- Audacity, macos universal dmg
  ('ff6cad670befee96fee563056965fa5e17bfa8c7ea3aba10c461c18799409e22'),  -- Audacity, windows x64 msi
  ('1210dd4c708746e1760575f0c65cfa600bc435a759471165eda8c36e308b4629'),  -- balenaEtcher, linux x64 deb
  ('93e01f2fc970e8f6d6fd3a5eded7c3e3bf102a31514476868a9dd72113691ebf'),  -- balenaEtcher, macos arm64 dmg
  ('f3b5c747450109a90482262349600f92196f9961f8f1554ca0112e8697caf043'),  -- balenaEtcher, macos x64 dmg
  ('6d05593b1b08ae886ff85c4bb70db494d7c628538b18aecd54a436fcb19c078e'),  -- balenaEtcher, windows x64 exe
  ('e253cad56f1ea0ee2fb9d13ebe8a44f7dbe7232a506ba752cbe54c939c17bf44'),  -- Deskland Preview, windows x64 exe
  ('d84d44e5394ca3949d067b11bb2d94fafb6df51120e020598418ca1cc3ec3de2'),  -- Flameshot, linux x64 appimage
  ('ff2f63fb630992385a8738f45fb819051dd6a30ff87909a8e98bfbf21170df3d'),  -- Flameshot, macos arm64 dmg
  ('bb3ba6c0f556c32051795d7007409e4d5ec2d810adb6c4e6e58498eeb1b51204'),  -- Flameshot, macos x64 dmg
  ('69b8245ab4cb060e70716f493a7b2319e0421649d3e1b194a1b81503f3199a2d'),  -- Flameshot, windows x64 msi
  ('8d3e562526c93a5cecb099a6cde0afacc74ce36264cb4b0ac9365842adcd691b'),  -- HandBrake, linux x64 flatpak
  ('8d3de56b9a72146bb1804e53af56a97816509f98f478a520e8ea15499ed31309'),  -- HandBrake, macos universal dmg
  ('11935f48c0b8414c8ff944e3e24e19783980493522a0853f70e44f2e8bfdca67'),  -- HandBrake, windows x64 exe
  ('59f72c0ce3d70f929ced4e4343124705db55fb2aa1acf46d7c8dd1e5b7134b17'),  -- IINA, macos universal dmg
  ('b52889fd627ae7a1c609b91b2526ccd5d847ec6707ac6eb634553186dee4f705'),  -- KeePassXC, linux x64 appimage
  ('223d5c71ae6c11d48192c69fd582fd5f10047e91ebcebc014de33a42539b9519'),  -- KeePassXC, macos arm64 dmg
  ('002b805ede4d9755b554987b9c482fb8bab79ec01d18d1f70dbf3114e2f9469a'),  -- KeePassXC, macos x64 dmg
  ('4f105af5ba780428718c8be5614cf95deceed5cb3b474a9bd624c5df81cec6e5'),  -- KeePassXC, windows x64 msi
  ('e684e1ce0c60d7cffd3a2b182dc37bd7e88c29967a64a431a2c71be65b1d27e0'),  -- Maccy, macos universal zip
  ('e058da598b92f6ca674f4398c0b6fa49b3b5567ccfddccf6c6a5b23c5c625612'),  -- MonitorControl, macos universal dmg
  ('ce3267f5c4e7e42f847e00f4b20234da6150647203033cdde34a69593efc3152'),  -- Notepad++, windows x64 exe
  ('39f6de18a2729d8b38f4a61ca764091aadeb482b75d23c8b7922bc949e6f7b7a'),  -- OBS Studio, linux x64 deb
  ('c881f919b9f5e44f5021828828f519ee7d08f4a1b3bf86a42c5495f306aa33a2'),  -- OBS Studio, macos arm64 dmg
  ('44f0ffbff2dab3c8f77360498943d6fcb7c608a9f501298dc10e55727794dfa3'),  -- OBS Studio, macos x64 dmg
  ('dd4ad6c5de5ed5ed0883d96b7eb537dae3184b99e873c8d705895b7530d1171d'),  -- OBS Studio, windows x64 exe
  ('272c0a3278a8035dd3fcee9dc124783cc27d4c8b9f820684704034b0786b6863'),  -- Prism Launcher, linux x64 appimage
  ('63119db454dc06ecde41bcee519962e7c2d55d8befa5ab3198c7a8f29afe8181'),  -- Prism Launcher, macos universal dmg
  ('13ec8066b9ac3f05d6a9ed75dbc7614df9153d925a9e2dee2e2a7f9789eb32a1'),  -- Prism Launcher, windows x64 exe
  ('95ac2ee5c1b90a562fc240dcff1b65833ecb17e17451e4d30d192ff23f200bfd'),  -- qBittorrent, linux x64 appimage
  ('67d6b55c8da4ded29212f490c17f172c311d4d263974bcaea23ddacf06a8ced6'),  -- qBittorrent, macos universal dmg
  ('be11da32eeaedba833c0c05a01f763f0528c41afd020addfdf0f5c9b8d2f0984'),  -- qBittorrent, windows x64 exe
  ('b01cbc6308cbaa9130c80dd51e326abe404eda78e1485c5f090167270173827a'),  -- Rectangle, macos universal dmg
  ('9ba9e4f84956ddbe72199876d2b14380eadef4c604a0e6d203367c0a91a46df3'),  -- RustDesk, linux x64 appimage
  ('351ad84e10042e061170287ef5332c9fd8d2c8a41596441ea1fefbc452f4f26f'),  -- RustDesk, linux x64 deb
  ('9ba7e31579d205f8e45aa2701f476f0bd42800f816a98167adec51202c98eb0a'),  -- RustDesk, macos arm64 dmg
  ('394f9951c073bc5c6e26a99fe91da84f97287fb4ba933f626bd1afeb90a0120c'),  -- RustDesk, macos x64 dmg
  ('24102101febd3cecd44a31b015c36221bb21bd5369a580435252b43353888cd9'),  -- RustDesk, windows x64 exe
  ('0ac699fde6d29c53ec135864509a7b802fa2e9004484f34165095e5a744d4c0f'),  -- ShareX, windows x64 exe
  ('a6de60051f0d17b01f270c7813c9f2e79942e1dbf272b67c7a2504ba5dfd7026'),  -- Stats, macos universal dmg
  ('cfa208c508214d77abae4b3ce41132c7bfc088ac2ed4ca464f3726c87b6b4e58'),  -- Stream Goat, linux x64 deb
  ('d10074fe8119ae7b461312b66831ce41153e51376762136893a18d70d4b6fc63'),  -- Stream Goat, linux x64 flatpak
  ('ed07f5b727cde28ccffd0a53f119f0da6eee9c5b8f722f6ad1e8571484f0c013'),  -- Stream Goat, windows x64 msi
  ('6f80297a853bcf8cda114ff131b5c0a8c9a4d96a2a9c3dee1f04c39c54206846'),  -- Sunshine, linux x64 appimage
  ('795f03a389c5726f9a7b15f501dc1ddf204b442cae565859ac83aae027a9e07c'),  -- Sunshine, macos arm64 dmg
  ('764b11674babac0cd838c2883359207a481c462f355ccbfd1ec91f6d44672101'),  -- Sunshine, macos x64 dmg
  ('1d7fed8beecd5889dc7ff14cf9f42d6d38f37c3066c13c6c2a5f4e91847e0ccf'),  -- Sunshine, windows x64 msi
  ('4e5f6cf2eaebcef1dbf5ef397fd35472d57c23ba06fa08be1b23803cb5982e94'),  -- UniGetUI, windows x64 exe
  ('988330df203f4d2dbfb9ee0052a0356a27af7c0a2a7ff606424c531ae4a7b538'),  -- VSCodium, linux x64 deb
  ('da2d91385ae73594b13208bc9df20cf4d905a94f84796a33bb3e09162481e475'),  -- VSCodium, macos arm64 dmg
  ('a9df6a0aa4c17b3ba3c0e71a329d473ab54d570a8254b813739b185264e02920'),  -- VSCodium, macos x64 dmg
  ('012125ae30f70d1c2f6366ec8c47aa0e293f0e799b704c0eb3721089f69bbdca'),  -- VSCodium, windows x64 exe
  ('6faf1458d6b77315b9db8d1e5d2ce8d38bf0b0ed31b70d546abc040760da3eba'),  -- Zed, linux x64 tar.gz
  ('5d80497d046a802b9b9f418a35a3ff6ff31ccb691bcbba4328a8f0168e626938'),  -- Zed, macos arm64 dmg
  ('41f993a702f64ade9d17f717faa7ea9888b9586d5d35f493834937c889017695'),  -- Zed, macos x64 dmg
  ('086eb590a4baac086b65cf93e572acccfc877fc3eec4ecc9255bff5458a01f33'),  -- Zen Browser, linux x64 appimage
  ('16a9a3919fc8c57df82044066099a216dc8d27662caeec238f977e8c39810958'),  -- Zen Browser, macos universal dmg
  ('5f29eb21ebc749bda9d576b6dc0145c1218dab2ce83c2410ac7c06fff45c2f17'),  -- Zen Browser, windows x64 exe
  ('fb68f3818ee32ceb8a8d83988cbbd86a063e55bb93fbbc81cc67cfb28be5d2bb'),  -- Amnezia VPN, macos x64 pkg
  ('58ecdebd470cf74b5db081d18f0ab310d618b17f6defb55ce07804493c129d19'),  -- Amnezia VPN, windows x64 exe
  ('0338235f2391744ec4ce11b624e5d4b1ff59b344175f91d5e7d7c2c65fd59641'),  -- Azahar, linux x64 appimage
  ('a23434a62f920db9616c3b88c1ab61d00a1dfd12743491215fc2152b93310aa0'),  -- Azahar, macos universal zip
  ('f4532120cddd4197b243e3c69d82eac50f93ce200344f3b4803b0351e425d6a5'),  -- Azahar, windows x64 exe
  ('55cca1ae2de34e50037fecb7baf94de43e7aaf7409fb715cc944b7850fb43e78'),  -- Bitwarden, linux x64 appimage
  ('8b74ca4a30f2e2c0def160140484bd674179e9fcaca59c4c1bd6e36d9bce814d'),  -- Bitwarden, linux x64 deb
  ('80cef91d20762d4454a90f576b3b176b92429d6b580b6f8816899689f6dea1c5'),  -- Bitwarden, macos universal dmg
  ('b42cd44a50005c4bae9779ce6376051336722da3de0672fb5260d9c472a0cb25'),  -- Brave, linux x64 deb
  ('3adb7cb9cf76eb9c4083a8eb763267db2f56bc07709fa9fc0223cec6186d8da9'),  -- Brave, macos arm64 dmg
  ('e57cb8ed8c843e3f82bc98dc0d0567bed0562e6452c1d86a98e46a8059ed30f2'),  -- Brave, macos x64 dmg
  ('9fe16c1b7b2b79555cf063bb63e21279860e68bb1325a0be560b36d38c983549'),  -- Brave, windows x64 exe
  ('ed4559203f9212cd9a265dd5cdec08219b8918f5b7fea75f9a32a67ac688bd01'),  -- Dolphin Emulator, linux x64 appimage
  ('e5a447e2dd97db22d264b96474112fb87401cbbecefe740a8cbe1070c8151472'),  -- Dolphin Emulator, linux x64 flatpak
  ('04b2c9711ac2ff41a9b2043075d267fa6db603050966b93a3ff740df28de54f0'),  -- Dolphin Emulator, macos universal dmg
  ('3e0d8518211944cb837f680153e4db28079399c85bbc6f26a0b4ea3771806b62'),  -- Ente Auth, linux x64 appimage
  ('252800cc91404de982a00b6174a8f79da3380754c7aba482544329f4d90edde2'),  -- Ente Auth, linux x64 deb
  ('9c05d588b612d697f50d5b54cce1677cfac3c38a9aa32910279f68cd81f6c718'),  -- Ente Auth, macos universal dmg
  ('c1ee9f3afc58f5b7e97894e881a80c762f846e25e52c4a4e2179227ea0116b60'),  -- Ente Auth, windows x64 exe
  ('529cda560bc027c9f34ce4a42f34c277cff07a19d5fc5d5ed604d827f0212061'),  -- Firefox, linux x64 deb
  ('ee89a010cdb8febbc9883fa48b690f5c301971a0ea40050920242a50bacb62e6'),  -- Firefox, macos universal dmg
  ('5c5920bc40f1bc130adfefa1a97ccf39153f9fac7ebcacbb40788f605a7d7b93'),  -- Firefox, windows x64 exe
  ('f6a40ea276e1c3e843cb49eab1f840d72534d9fb217859e17148b95b10f7b134'),  -- Fladder, linux x64 appimage
  ('01fef7d86ed619535160a7490069d6ad6b536e6c7671953992bf3af8e0f4fdb4'),  -- Fladder, linux x64 flatpak
  ('468f095d5e12c0950766f478df789207cade4ab62db3f005b2bcd448a7920f8e'),  -- Fladder, macos universal dmg
  ('5b219386145b06e6a3bc6755e99bebc9e3e8bd900a4c01ee8b97a6ddceafa081'),  -- Fladder, windows x64 exe
  ('07e6565e8479a6789ca6456924a91ce886e7167f83864f0ba20bc328e9b6e4cb'),  -- Hiddify, linux x64 appimage
  ('f90762994b274e0b51c871739f4b6bc8ea7cda3139f897efc49e101fc5c00d77'),  -- Hiddify, linux x64 deb
  ('5d095a63af1130535f3f2dc50342242df2c2ea5bc153151c8ef79923cc6cbd3f'),  -- Hiddify, macos universal dmg
  ('817bf87f2d0c268f4b5c1169784ac19c5acd60d59a006e928a8c44b685997164'),  -- Hiddify, windows x64 exe
  ('c015ff90600864ce4498b2a56166a86fbfef1afc5b4e7f0e294f1c9cefc89b57'),  -- Joplin, linux x64 appimage
  ('10738ea27c45ab2fb5d5ddb9ce7bfbc548f95b735dfa85476f6c3a4bd6419a8b'),  -- Joplin, linux x64 deb
  ('0691a898fe0e4642121136a147d58ac3269acc493cf332968726a88dc4cf16ee'),  -- Joplin, macos arm64 dmg
  ('fe03293923fbb1bac883e5977ce5103cf55af549fa33b1acdb6de0e4dc59f8d0'),  -- Joplin, macos x64 dmg
  ('4759ffbe0e6bfe126ff27025b151a803333ed05afe97a9407b5457812a6800ff'),  -- LocalSend, linux x64 appimage
  ('18b5973b332144b75470f1a28d51321da33ba698e286211226fe5278a0181ef8'),  -- LocalSend, linux x64 deb
  ('92e70bef9a521623de8e2575fe2f2092e72e72fa7c5482b8b4db3ce6a6649b8c'),  -- LocalSend, macos universal dmg
  ('3769facc20090100b40b68836d8dee24fb4a7d5321124af6aad2281f483df98a'),  -- LocalSend, windows x64 exe
  ('d496c6fd7bb846325337dd1d39d83773686964341779d5ed7cd8219d08fe7cc9'),  -- Moonfin, linux x64 appimage
  ('62d8823441300566aedf1ecdf4c5b80bceb42794143e976d4b5ca59e42d3aeec'),  -- Moonfin, linux x64 deb
  ('55ade681683d026ff4801d80b9146efde77a940dfa1f43875276186203b0413e'),  -- Moonfin, macos universal dmg
  ('85b39f6c57c0c6034196052bcfb1a703a6429a7bb5e657d6f168d7abe9c892ec'),  -- Moonfin, windows x64 exe
  ('787b0dcbd42ae90620e76fb8d77d7c441ba6473a91c2d7fc3a0fc2466f992437'),  -- Moonlight Game Streaming, linux x64 appimage
  ('43617e5210d53968fcfb4a46526d1625a9056c6fe97e731673c31193dae776fc'),  -- Moonlight Game Streaming, macos universal dmg
  ('ee2a1b56ec83010f4f8a275bb71892a7dc7a3bc874dfaebe706b74d5d10831bd'),  -- Moonlight Game Streaming, windows x64 exe
  ('a0534be99ab4d7c0166c73b9f0c764c572916908fd61055eccc0b1988b7c0c50'),  -- Nextcloud, linux x64 appimage
  ('9ace8498adbdab7c7226b223f2d247203ce8001803fddbc9d63a3a4179f4c642'),  -- Nextcloud, macos universal pkg
  ('8d564a7df534fa33912186603dd6e39c94614a1da21a33a125a83b12fcb55f6d'),  -- Nextcloud, windows x64 msi
  ('f864abc0c82497b1487ba764f1b5332beb1673cd37ceb76c948f4d71fc73b8b5'),  -- Obsidian, linux x64 appimage
  ('e9423adc37eda5fd60abb335a4c3b5e008c204ec90dfb59b7ab68dc557bcaeaf'),  -- Obsidian, linux x64 deb
  ('fbe15c03e21526a54c8a770de4abbb3fa8b9771bdb8db5a6084c6b0ec50ec81c'),  -- Obsidian, macos universal dmg
  ('823bcc1156fd325d47cb8e125ebf0da78ad604627932e2a6ed02467179cf2e4c'),  -- Pano Scrobbler, linux x64 appimage
  ('d28984bb1c1376a49c76605c44b338fabd662b6972325f4e84a35609926079e5'),  -- Pano Scrobbler, linux x64 deb
  ('48c4783b7cdb4db87da8b13e00dbdddabd51287e37e326388a8d504a1f3c6dde'),  -- Pixel Wheels, linux x64 zip
  ('239b741bbbd4baf70ba55172f677fc8fabc9d50e03d894420a6677b0c1f9b861'),  -- Pixel Wheels, macos x64 zip
  ('7a87920415d95baab9993425b80adbb1ae793c697048045d169cdee4156aadf8'),  -- Pixel Wheels, windows x64 zip
  ('39c8fbfa9f36794d92f674213e02c5c5ba3a3accab1cb72c6c7c1eb4f2887298'),  -- PPSSPP, linux x64 appimage
  ('c331e06f6560e897eab5b1bba860a6845f65df998df4e3e3a1acdbdb9912bba4'),  -- PPSSPP, macos arm64 zip
  ('2daea2ef643667d199978168d4a45d15dea50a37d0136a6f5283a68855250b0c'),  -- PPSSPP, windows x64 zip
  ('4295e960d62b65d627cea5a9288f192853a470553311016c41a7206cbb89da90'),  -- ScummVM, linux x64 deb
  ('5614527fa57ffce14773c69923b96eeb7b1b135bcd96bfe74640ca341cad4598'),  -- ScummVM, macos universal dmg
  ('0d1dd3a541e303a70850c86863047c2994912f7b3552a8df77bd63aa806c086b'),  -- ScummVM, windows x86 exe
  ('19362d20a18c1ab9b91bac2a6eda7bba957848b9f8037a39bac603d595591201'),  -- Thunderbird, linux x64 deb
  ('99a10e67ac44332e05f3a199965e1fc05e07b9584a251bc75b55b1c2b2a38832'),  -- Thunderbird, macos universal dmg
  ('11fb2870b6709bc25ed8042d05f1eaf66d918cf3cc305bb672d421b7b9e65264'),  -- Thunderbird, windows x64 exe
  ('06729cac8712d555fefd47fab0573e441b898d8d4cc0cf78ed1f6cabe138b87b'),  -- Unciv, linux x64 zip
  ('273aa79459eee6f8ede00655c2d3d4eaca4267a240b3bef328e132fafaa7a92c'),  -- Unciv, windows x64 msi
  ('64a89d93cdd30b0e97131743e246373db82d6826ea882d265d46d74b136da2b7'),  -- VLC, macos arm64 dmg
  ('1ef6c903e2dc026d4e58ddf7b2a9ed0eb6f8caf80a9a9f46f96490340b962707'),  -- VLC, macos x64 dmg
  ('d711e1e1fe52052748c39080c7dce63f6b7e4c315efedf1774a3f1957b782ff3');  -- VLC, windows x64 exe

create temporary table ready on commit drop as
select d.id, d.app_id
from public.downloads d
join publish p on p.file_sha256 = d.file_sha256
join public.apps a on a.id = d.app_id
where d.kind = 'file' and d.status = 'draft' and d.post_id is null
  and a.owner_id is null and a.status in ('draft', 'live')
  and d.scan_status = 'clean' and (not d.scan_unseen or private.download_scan_confirmed(d.id));

-- Stream Goat also runs on Android. The TV app would show a listing without an APK, so it only goes live with its own.
update public.versions v set status = 'live'
from public.apps a
where a.id = v.app_id and a.package_name = 'io.github.sherazi5110.cloudstream' and a.status = 'draft' and v.status = 'draft'
  and v.file_sha256 = '7faed185c2dbc4d23768cdcbf30a2816ff2726ac952ba198b5938e1261377360'
  and v.cert_sha256 = a.cert_sha256 and public.scan_policy(v.id) = 'publish';
delete from ready r using public.apps a
where a.id = r.app_id and a.package_name is not null
  and not exists (select 1 from public.versions v where v.app_id = a.id and v.status = 'live');

update public.downloads d set status = 'live' from ready r where d.id = r.id;
-- Stream Goat's browser version.
update public.downloads d set status = 'live'
where d.kind = 'web' and d.status = 'draft' and d.app_id in (select app_id from ready);
update public.apps a set status = 'live' where a.status = 'draft' and a.id in (select app_id from ready);

-- Follow Stream Goat's releases for Android. The listed one counts as seen.
insert into public.app_sources (app_id, kind, locator, asset_name, last_seen)
select a.id, 'github_release', 'sherazi5110/stream-goat', 'streamgoat-android-universal.apk', 'V14.0.5'
from public.apps a
where a.package_name = 'io.github.sherazi5110.cloudstream' and a.status = 'live'
  and not exists (select 1 from public.app_sources s where s.app_id = a.id);
