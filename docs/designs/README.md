# FreeSail design reference

Source for each screen of the FreeSail design canvas. Use these as the visual spec:
copy exact sizes, spacing, corner radii, colors and font sizes from the inline styles.

- 1-home.html, 2-leaderboard.html, 3-app-page.html, 4-post-tv-handoff.html: TV screens, 1280x720 (scale to 1920x1080 / dp as needed)
- 5-post-phone-form.html, 6-post-preview.html, 9-share-page-phone.html: phone web companion, 390px wide
- 7-share-tv.html: TV share card with QR (1280x720)
- 8-share-image-square.html: generated share image, 1080x1080 (also make a 1080x1920 story version)

Notes:
- Files use a small template format ({{accent}} = #3D9BFF, the accent color). Ignore the <script> blocks and support.js; they only power the design tool.
- App icons, like counts and reports are sample data.
- Working = #2BD67B, broken = #F2555A, background = #0B0D11, fonts = Space Grotesk (headings/numbers) and Inter (body).
