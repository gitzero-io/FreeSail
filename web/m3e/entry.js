// The M3E (Material 3 Expressive) web components the store uses, bundled into
// landing/vendor/m3e.js by build.mjs. The site has no build step: add a component
// or icon here, run `npm ci && npm run build` in this folder, and commit the result.
import "@m3e/web/theme";
import "@m3e/web/core";
import "@m3e/web/icon";
import "@m3e/web/button";
import "@m3e/web/icon-button";
import "@m3e/web/chips";
import "@m3e/web/segmented-button";
import "@m3e/web/search";
import "@m3e/web/loading-indicator";
import { M3eSnackbar } from "@m3e/web/snackbar";

// Icons: the Material Symbols the TV app uses (rounded, filled), and the store's own for each system.
import "@m3e/icons/rounded/add";
import "@m3e/icons/rounded/android";
import "@m3e/icons/rounded/apps";
import "@m3e/icons/rounded/arrow_back";
import "@m3e/icons/rounded/arrow_forward";
import "@m3e/icons/rounded/build";
import "@m3e/icons/rounded/category";
import "@m3e/icons/rounded/check_circle";
import "@m3e/icons/rounded/devices";
import "@m3e/icons/rounded/download";
import "@m3e/icons/rounded/error";
import "@m3e/icons/rounded/extension";
import "@m3e/icons/rounded/favorite";
import "@m3e/icons/rounded/home";
import "@m3e/icons/rounded/info";
import "@m3e/icons/rounded/laptop_mac";
import "@m3e/icons/rounded/leaderboard";
import "@m3e/icons/rounded/live_tv";
import "@m3e/icons/rounded/mood";
import "@m3e/icons/rounded/movie";
import "@m3e/icons/rounded/music_note";
import "@m3e/icons/rounded/open_in_new";
import "@m3e/icons/rounded/pause";
import "@m3e/icons/rounded/mobile";
import "@m3e/icons/rounded/photo_library";
import "@m3e/icons/rounded/play_arrow";
import "@m3e/icons/rounded/public";
import "@m3e/icons/rounded/schedule";
import "@m3e/icons/rounded/search";
import "@m3e/icons/rounded/share";
import "@m3e/icons/rounded/shield";
import "@m3e/icons/rounded/sports_esports";
import "@m3e/icons/rounded/star";
import "@m3e/icons/rounded/tag";
import "@m3e/icons/rounded/terminal";
import "@m3e/icons/rounded/trending_up";
import "@m3e/icons/rounded/tv";
import "@m3e/icons/rounded/verified";
import "@m3e/icons/rounded/window";

window.M3eSnackbar = M3eSnackbar;
