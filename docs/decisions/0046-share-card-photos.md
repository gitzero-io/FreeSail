# 0046: The share card as a photo

Date: 2027-01-02

The owner wants a good-looking share card that is shown as a photo, easy to save and to share.

- **Share opens the card**, in the store and on the page behind a shared link (`landing/js/sharecard.js`). It is square with
  rounded corners; horizontal and vertical are one press away. The picture is a PNG, so the corners are see-through.
- **Drawn in the visitor's browser**, when asked for. Nothing is stored or uploaded, and a new app has a card at once.
  The link-preview cards (decision 0032) stay as they are; both use the same words, colours and waves.
- **Buttons:** share the photo, save it, share or copy the link. Where a browser can't share files, the photo can be copied.
- **A QR code**, because a link can't be pressed in a photo. It is the same link as before, with the sharer's referral code
  if they have one, and is made in the browser (`landing/vendor/qrcode.js`, qrcode-generator 1.4.4, MIT, unchanged).
- 18+ apps have no share button, so no card.
- **Known limit:** apps that turn pictures into JPEG fill the see-through corners with one colour.
