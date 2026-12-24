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
