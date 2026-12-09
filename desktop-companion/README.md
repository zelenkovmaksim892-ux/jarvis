# Jarvis PC companion (prototype)

This is the first desktop-side slice of the future Jarvis worker. It is intentionally limited to secure pairing and status discovery. It does **not** run shell commands, modify files, flash devices, or place trades.

## What it does

- Runs a small HTTP API bound to 127.0.0.1 only.
- Uses Tailscale Serve to make that loopback API reachable over HTTPS only inside your private Tailscale network.
- Displays a short-lived QR code containing the endpoint and a one-time pairing secret.
- Requires a person at the computer to approve every new phone.
- Issues a random per-device bearer token; only its SHA-256 hash is stored on the computer.
- Exposes an empty capability list until the later worker tools are implemented.

The companion never configures Tailscale Funnel and never listens on 0.0.0.0.

## Prerequisites

1. Install Python 3.10 or newer.
2. Install Tailscale on the computer and Android phone: https://tailscale.com/download
3. Sign in to the same private Tailscale network on both devices.
4. Enable HTTPS certificates for the tailnet if Tailscale asks.

Tailscale is used because the computer may be far away from the phone. It avoids router port-forwarding and does not publish the worker to the public internet. The Android Tailscale app must also be signed in to that same tailnet. The Jarvis app includes the QR-pairing screen under Agents → Connect computer.

## Start

Open a terminal in this folder.

Windows:
    py -m venv .venv
    .venv\Scripts\activate
    py -m pip install -r requirements.txt
    py pc_companion.py

macOS / Linux:
    python3 -m venv .venv
    . .venv/bin/activate
    python -m pip install -r requirements.txt
    python pc_companion.py

Press **Показать QR и включить связь**. The first run may ask Tailscale to enable HTTPS for the tailnet. On Android, open Jarvis → Agents → Connect computer → Scan QR code. A request appears in the desktop window; approve it there.

## Security boundary

- Pairing QR expires after three minutes and can be claimed only once.
- A new device remains pending until explicitly approved at the computer.
- Device credentials are random and revocable; only hashes are persisted.
- The API listens only on loopback; Tailscale Serve supplies tailnet-only HTTPS.
- Do not replace Tailscale Serve with Tailscale Funnel.
- The current capabilities endpoint intentionally returns an empty list. No remote execution API exists yet.

## Current status

The desktop QR pairing prototype and Android QR scanning, encrypted token storage, connection status screen, and disconnect flow are implemented on the development branch. Task dispatch, per-tool approval, audit log, and sandboxed execution are still subsequent stages. The desktop worker currently advertises no executable capabilities. Do not treat this prototype as a completed autonomous worker.
