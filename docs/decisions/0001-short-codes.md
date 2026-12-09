# 0001 — How short codes are assigned

**Status:** accepted (M1, 2026-12-09). Implements SPEC §4.5.
**Code:** `backend/supabase/migrations/20261209000200_short_codes.sql`
**Tests:** `backend/supabase/tests/short_codes_test.sql`

## Decision

- **Registry.** Every code ever issued is a row in `short_codes`. Rows can't be
  deleted, reassigned or un-retired (trigger), so a code is never reused.
  Removing an app or stack sets `retired_at` on its code.
- **Reserved.** `is_reserved_code()` = pattern rules (one repeated digit,
  consecutive runs like 12345/54321, repeating patterns like 12121 or 123123)
  plus the editable `reserved_codes` table. A trigger refuses reserved codes on
  every insert, whichever path tries it.
- **Scrambled auto-codes.** One counter per length (5, 6, 7 digits). Each
  counter value goes through a keyed Feistel shuffle with cycle-walking, which
  maps `0..10^L-1` onto itself one-to-one. So codes look random and can't be
  walked, yet the allocator never produces the same code twice. Reserved codes
  and codes already taken by a custom claim are skipped.
- **Length rollover.** Move to the next length once 70% of a length's counters
  have been used. 7 digits runs to 100%, then allocation fails with
  `code_space_exhausted` (about 7 million codes in total).
- **Custom codes.** `claim_custom_code()` needs `users.approved_post_count >= 1`
  and a free, non-reserved 5-7 digit code. Retired codes count as taken.
- **Who can call it.** Only the backend (`service_role`). App clients can't
  allocate or claim codes directly.

## Things not to do

- **Never change `private.code_scramble_key`** after codes have been issued.
  The skip-if-taken check would still prevent duplicates, but the allocator
  would waste counters and lose its no-collision guarantee.
- Don't delete rows from `short_codes`. The trigger blocks it on purpose.

## Error messages (for the M2 endpoint)

All raised as SQLSTATE `P0001` with these messages:
`code_invalid`, `code_reserved`, `code_taken`, `custom_code_not_allowed`,
`already_has_code`, `ref_not_found`, `code_space_exhausted`.
