# FreeSail

A community app store for Android TV / Google TV. See `docs/SPEC.md`.

| Folder     | What's in it |
|------------|--------------|
| `tv-app/`  | Android TV app (Kotlin, Compose for TV). Open this folder in Android Studio. |
| `backend/` | Supabase: SQL migrations, RLS policies, Edge Functions |
| `worker/`  | APK ingest worker (only if Edge Functions can't parse APKs) |
| `web/`     | Phone companion (Next.js), not in phase 1 |
| `docs/`    | Spec and decision records |
