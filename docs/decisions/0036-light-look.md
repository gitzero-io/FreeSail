# 0036: A light look

Date: 2026-12-31

The owner wants a light mode, and one that follows the device.

- **Three choices:** Dark, Light, and same as the device. In the TV app under Settings, Appearance; in the store behind the
  half-filled circle at the top. The website remembers it in the browser and uses it on its other pages too.
- **Dark stays the default,** so nothing changes for anyone who doesn't choose.
- **Same names, other values:** `FsColors` picks from two palettes, `css/fs.css` overrides its variables under
  `data-look="light"`. New screens get both looks if they use those, and never a colour of their own.
- **Text keeps at least 4.5:1** against pages, cards and controls in both looks (`LookTest`).
- **Always dark:** the opening with the sails, games, enlarged screenshots, and the TV download page, which old TV browsers open.
- **Many TVs have no dark or light setting of their own.** What "same as this device" shows there is up to the TV.
