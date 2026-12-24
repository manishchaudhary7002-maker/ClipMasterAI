# ClipMaster AI — Cloud Semantic AI Backend

This folder contains the Cloudflare Worker backend for semantic scene planning.

## What it does
- Receives transcript text and optional speech-word timestamps only.
- Uses Cloudflare Workers AI to understand Hindi, Roman Hindi, and English by meaning.
- Returns up to 8 distinct scene ideas with searchable visual prompts, mood, timestamps, reason, and confidence.
- Does **not** upload the source video or audio.

## Free usage
Cloudflare Workers AI currently documents a free daily allocation. It is limited and can change; requests can stop when the daily allowance is exhausted. This is not unlimited free hosting.

## Deploy
1. Create a Cloudflare Worker project from this folder.
2. Enable the Workers AI binding named `AI`.
3. Deploy with Wrangler.
4. Keep account credentials and deployment tokens in Cloudflare/GitHub secret storage. Never commit tokens to this repository or put them in the Android APK.

The Android app is not connected to this Worker until a deployment URL and a secure app-access strategy are configured. Do not publish this endpoint as an unrestricted public service; add rate limiting and abuse protection before production use.

## Current implementation notes
- Request body is capped at 256 KB; transcript text is capped at 16,000 characters.
- Optional clip duration is capped at one hour and returned scene times are clamped to it.
- Scene output is normalized, sorted by start time, limited to 8 entries, and duplicate visual queries are removed.
- This Worker currently has no caller authentication or rate limiter. The absence of browser CORS headers is not authentication; do not expose the URL publicly or connect it to the released app until an access-control and abuse-control design is in place.
- The Android APK must not contain a shared secret. A public endpoint cannot be made private merely by hiding its URL in the app.
