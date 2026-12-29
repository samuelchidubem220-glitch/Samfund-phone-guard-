# SAMFUND PHONE GUARD — Web Application (PWA)

Official responsive web application and Progressive Web App (PWA) for **SAMFUND PHONE GUARD**, owned by **SAMFUND GADGETS**.

The original native Android Kotlin / Jetpack Compose project remains **completely untouched** in `/app` as a reference.

## Features
- Responsive public landing page and mobile-first security console (sidebar on desktop, bottom navigation on mobile)
- Real backend server (`server.js`) with SQLite database (`node:sqlite`, parameterized prepared statements)
- Secure user registration and login (`scrypt` salted password hashing + in-memory Bearer sessions)
- Private 4-digit Owner PIN verification (no default PIN; server-verified before lock requests, stolen reports, history clear, and device removal)
- Real browser GPS Geolocation API with explicit owner permission (no fake coordinates, no sample devices)
- Embedded **Google Maps** + one-tap **Open in Google Maps** launch for verified coordinates
- **WhatsApp** location sharing and pairing-code sharing links
- Single-use expiring pairing codes (`SF-XXXX-XXXX`) requiring explicit second-device consent
- Valid PWA manifest (`manifest.webmanifest`), uploaded SAMFUND GADGETS logo icons (`192`, `512`, maskable, Apple touch), service worker (`sw.js`), and Install-to-Home-Screen prompt

## Running Locally (Node.js 22.5+)
```bash
cd web
cp .env.example .env
npm start
```
Open `http://localhost:8080` (browser Geolocation works on `localhost` and HTTPS origins).

## Automated Tests
```bash
cd web
npm test
```

## HTTPS Deployment
Deploy the `web/` folder using the included `Dockerfile` on any HTTPS-terminating host (such as Google Cloud Run, Render, or Railway). Set:
- `PORT=8080`
- `DATA_DIR=/data` (mount a persistent volume for SQLite)
- `APP_ORIGIN=https://your-domain.example`
- `SESSION_SECRET=<random-64-char-hex-string>`
