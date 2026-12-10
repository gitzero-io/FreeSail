# FreeSail brand

Brand blue: #3D9BFF (same as the app's accent color). "Free" is white, "Sail" is #3D9BFF. Background is black.

- freesail-logo.png: full logo (sails + "FreeSail" wordmark) on a black rounded square, 1254x1254
- freesail-icon-sails.png: sails only, 512x512, for small sizes (nav bar, favicon, share cards)
- freesail-tv-banner-320x180.png: Android TV banner. Put it in res/drawable-xhdpi/banner.png and set
  android:banner="@drawable/banner" on the <application> (or the leanback launcher <activity>) in AndroidManifest.xml.
  Without it the app won't show properly on the Android TV / Google TV home screen.
- freesail-tv-banner-640x360.png: same banner at 2x, for drawable-xxhdpi or store/marketing use

Still to make from these: adaptive launcher icon (sails on #000000) for mipmap-* folders.
