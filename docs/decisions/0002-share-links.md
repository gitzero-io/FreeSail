# 0002 Share links and referral codes

Date: 2026-12-09. Status: accepted, pending owner confirmation (SPEC §4.9 says "username").

- Links: `freesail.app/a/<code>` for apps, `/s/<code>` for stacks, plus `?ref=<ref_code>`.
- `ref_code` is a random 10-character code per user, not a username. Users have no unique
  username (`display_name` repeats and changes), and a random code doesn't expose anyone's name.
- Shares go through `record_share` only: same visibility as `lookup_code`; 18+, removed and
  draft targets are refused; a stack with any 18+ or non-live app is refused; 200 shares/day.
- `claim_referral`: once per account, within 7 days of sign-up, never yourself; unknown codes
  return false so codes can't be probed.
- `top_sharers` counts only non-anonymous accounts. Anonymous TV device accounts are free to
  create and would let anyone farm referrals; they count once the person signs in (phase 2).
