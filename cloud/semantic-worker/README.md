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
- The Worker now uses a Cloudflare per-IP rate-limit binding (10 requests per 60 seconds) and fails closed if the binding or edge client IP is unavailable. This is abuse reduction, not caller authentication; a public endpoint can still be called by anyone and IPs can be shared or rotated.
- Do not treat rate limiting as authentication. Before broad public release, put the Worker behind an authenticated server-side gateway or equivalent access-control layer. Never embed a shared secret in the Android APK.
- The Android APK must not contain a shared secret. A public endpoint cannot be made private merely by hiding its URL in the app. The Android app remains disconnected until a real deployment URL and a safe access-control strategy are available.

## Local validation
Run `npx wrangler@4 deploy --dry-run --config cloud/semantic-worker/wrangler.toml` to validate the Worker bundle and Wrangler bindings without deploying it.
