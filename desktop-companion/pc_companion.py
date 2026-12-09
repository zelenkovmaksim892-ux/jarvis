#!/usr/bin/env python3
"""Jarvis PC companion: private Tailscale Serve endpoint and one-time device pairing.

The HTTP server binds to loopback only. Tailscale Serve provides HTTPS inside the
private tailnet; this program never configures Tailscale Funnel or a public listener.
"""
from __future__ import annotations

import hashlib
import json
import os
import re
import secrets
import shutil
import subprocess
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from typing import Any

APP_NAME = "Jarvis PC"
VERSION = "0.1.0"
HOST = "127.0.0.1"
PORT = 0
SERVE_PATH = "/jarvis-pc"
PAIRING_TTL_SECONDS = 180
MAX_BODY_BYTES = 8192
TAILSCALE_DOWNLOAD = "https://tailscale.com/download"


def digest(value: str) -> str:
    return hashlib.sha256(value.encode("utf-8")).hexdigest()


def app_data_dir() -> Path:
    base = os.environ.get("LOCALAPPDATA") or os.environ.get("XDG_CONFIG_HOME")
    root = Path(base) if base else Path.home() / ".config"
    path = root / "JarvisPC"
    path.mkdir(parents=True, exist_ok=True)
    return path


class PairingStore:
    """Short-lived pairing challenges and hashed, revocable device credentials."""

    def __init__(self, path: Path):
        self.path = path
        self.lock = threading.RLock()
        self.challenge = secrets.token_urlsafe(32)
        self.challenge_expires = time.time() + PAIRING_TTL_SECONDS
        self.challenge_used = False
        self.pending: dict[str, dict[str, Any]] = {}
        self.devices: dict[str, dict[str, str]] = {}
        self._load_devices()

    def _load_devices(self) -> None:
        try:
            raw = json.loads(self.path.read_text(encoding="utf-8"))
            if isinstance(raw, dict):
                self.devices = {
                    str(k): {"name": str(v.get("name", "Устройство"))}
                    for k, v in raw.items() if isinstance(v, dict)
                }
        except (OSError, ValueError):
            self.devices = {}

    def renew_challenge(self) -> None:
        with self.lock:
            self.challenge = secrets.token_urlsafe(32)
            self.challenge_expires = time.time() + PAIRING_TTL_SECONDS
            self.challenge_used = False
            self.pending.clear()

    def _save_devices(self) -> None:
        self.path.parent.mkdir(parents=True, exist_ok=True)
        temporary = self.path.with_suffix(".tmp")
        temporary.write_text(json.dumps(self.devices, ensure_ascii=False, indent=2), encoding="utf-8")
        try:
            os.chmod(temporary, 0o600)
        except OSError:
            pass
        temporary.replace(self.path)

    def claim(self, supplied_secret: str, device_id: str, device_name: str) -> str | None:
        with self.lock:
            if self.challenge_used or time.time() > self.challenge_expires or not secrets.compare_digest(
                digest(supplied_secret), digest(self.challenge)
            ):
                return None
            if not device_id or len(device_id) > 128 or not device_name or len(device_name) > 80:
                return None
            self.challenge_used = True
            request_id = secrets.token_urlsafe(24)
            self.pending[request_id] = {
                "device_id": device_id,
                "device_name": device_name,
                "created": time.time(),
                "state": "pending",
            }
            return request_id

    def pending_requests(self) -> list[tuple[str, str]]:
        with self.lock:
            now = time.time()
            expired = [key for key, value in self.pending.items()
                       if now - float(value["created"]) > PAIRING_TTL_SECONDS]
            for key in expired:
                self.pending.pop(key, None)
            return [(key, str(value["device_name"])) for key, value in self.pending.items()
                    if value["state"] == "pending"]

    def decide(self, request_id: str, allow: bool) -> bool:
        with self.lock:
            item = self.pending.get(request_id)
            if not item or item["state"] != "pending":
                return False
            if allow:
                token = secrets.token_urlsafe(48)
                item["token"] = token
                item["state"] = "approved"
                self.devices[digest(token)] = {
                    "name": str(item["device_name"]),
                    "device_id": str(item["device_id"]),
                }
                self._save_devices()
            else:
                item["state"] = "denied"
            return True

    def poll(self, request_id: str) -> dict[str, Any]:
        with self.lock:
            item = self.pending.get(request_id)
            if not item or time.time() - float(item["created"]) > PAIRING_TTL_SECONDS:
                return {"state": "expired"}
            if item["state"] == "approved" and not item.get("delivered"):
                return {"state": "approved", "device_token": item["token"]}
            return {"state": item["state"]}

    def complete_pairing(self, request_id: str, token: str) -> bool:
        with self.lock:
            item = self.pending.get(request_id)
            if not item or item.get("state") != "approved" or item.get("delivered"):
                return False
            if not secrets.compare_digest(digest(token), digest(str(item.get("token", "")))):
                return False
            item["delivered"] = True
            item.pop("token", None)
            return True

    def is_authorized(self, token: str) -> bool:
        if not token:
            return False
        with self.lock:
            return digest(token) in self.devices

    def revoke(self, token_hash: str) -> bool:
        with self.lock:
            if token_hash not in self.devices:
                return False
            del self.devices[token_hash]
            self._save_devices()
            return True

    def device_entries(self) -> list[tuple[str, str]]:
        with self.lock:
            return [(key, value["name"]) for key, value in self.devices.items()]


class JarvisHandler(BaseHTTPRequestHandler):
    store: PairingStore

    def log_message(self, _format: str, *_args: Any) -> None:
        # Never log URLs, request bodies, pairing secrets or Authorization headers.
        return

    def _send(self, status: int, payload: dict[str, Any]) -> None:
        body = json.dumps(payload, ensure_ascii=False).encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-store")
        self.send_header("X-Content-Type-Options", "nosniff")
        self.end_headers()
        self.wfile.write(body)

    def _body(self) -> dict[str, Any] | None:
        try:
            length = int(self.headers.get("Content-Length", "0"))
            if length <= 0 or length > MAX_BODY_BYTES:
                return None
            value = json.loads(self.rfile.read(length))
            return value if isinstance(value, dict) else None
        except (ValueError, OSError):
            return None

    def _authorized(self) -> bool:
        scheme, _, token = self.headers.get("Authorization", "").partition(" ")
        return scheme.lower() == "bearer" and self.store.is_authorized(token.strip())

    def do_GET(self) -> None:  # noqa: N802
        path = self.path.split("?", 1)[0]
        if path.startswith(SERVE_PATH + "/"):
            path = path[len(SERVE_PATH):]
        if path == "/v1/health":
            self._send(200, {"service": APP_NAME, "version": VERSION, "status": "ready"})
            return
        if path.startswith("/v1/pair/status/"):
            request_id = path.rsplit("/", 1)[-1]
            self._send(200, self.store.poll(request_id))
            return
        if path == "/v1/capabilities":
            if not self._authorized():
                self._send(401, {"error": "unauthorized"})
                return
            # Deliberately empty until individual, approval-gated worker tools are implemented.
            self._send(200, {"capabilities": [], "message": "Рабочие инструменты ещё не включены."})
            return
        self._send(404, {"error": "not_found"})

    def do_POST(self) -> None:  # noqa: N802
        path = self.path.split("?", 1)[0]
        if path.startswith(SERVE_PATH + "/"):
            path = path[len(SERVE_PATH):]
        data = self._body()
        if path == "/v1/pair/complete":
            if not data or not self.store.complete_pairing(
                str(data.get("request_id", "")), str(data.get("device_token", ""))
            ):
                self._send(403, {"error": "pairing_completion_rejected"})
                return
            self._send(200, {"state": "paired"})
            return
        if path == "/v1/device/disconnect":
            if not self._authorized():
                self._send(401, {"error": "unauthorized"})
                return
            scheme, _, token = self.headers.get("Authorization", "").partition(" ")
            self.store.revoke(digest(token.strip()))
            self._send(200, {"state": "revoked"})
            return
        if path != "/v1/pair/claim":
            self._send(404, {"error": "not_found"})
            return
        if not data:
            self._send(400, {"error": "invalid_request"})
            return
        request_id = self.store.claim(
            str(data.get("pairing_secret", "")),
            str(data.get("device_id", "")),
            str(data.get("device_name", "")),
        )
        if not request_id:
            self._send(403, {"error": "pairing_expired_or_invalid"})
            return
        self._send(202, {"request_id": request_id, "state": "pending_approval"})


class CompanionServer:
    def __init__(self, store: PairingStore):
        self.store = store
        handler = type("BoundJarvisHandler", (JarvisHandler,), {"store": store})
        self.server = ThreadingHTTPServer((HOST, PORT), handler)
        self.server.daemon_threads = True
        self.port = int(self.server.server_address[1])
        self.thread = threading.Thread(target=self.server.serve_forever, daemon=True)

    def start(self) -> None:
        self.thread.start()

    def stop(self) -> None:
        self.server.shutdown()
        self.server.server_close()


def find_tailscale() -> str | None:
    found = shutil.which("tailscale")
    if found:
        return found
    candidates = [
        Path(os.environ.get("ProgramFiles", r"C:\Program Files")) / "Tailscale" / "tailscale.exe",
        Path(os.environ.get("ProgramFiles(x86)", r"C:\Program Files (x86)")) / "Tailscale" / "tailscale.exe",
    ]
    return next((str(path) for path in candidates if path.is_file()), None)


def tailscale_dns_name(binary: str) -> str | None:
    result = subprocess.run([binary, "status", "--json"], capture_output=True, text=True, timeout=12, check=False)
    if result.returncode != 0:
        return None
    try:
        data = json.loads(result.stdout)
        name = str(data.get("Self", {}).get("DNSName", "")).rstrip(".")
        return name if name.endswith(".ts.net") else None
    except (ValueError, AttributeError):
        return None


def start_private_serve(binary: str, port: int) -> str:
    """Expose only the loopback service to this tailnet, never to the public internet."""
    result = subprocess.run(
        [binary, "serve", "--bg", "--set-path=" + SERVE_PATH, str(port)],
        capture_output=True, text=True, timeout=20, check=False,
    )
    output = (result.stdout or "") + "\n" + (result.stderr or "")
    consent = re.search(r"https://login\.tailscale\.com/[^\s]+", output)
    if consent:
        import webbrowser
        webbrowser.open(consent.group(0).rstrip(".,)"))
        raise RuntimeError("Tailscale просит разрешить HTTPS-сертификаты. Заверши подтверждение в браузере и снова нажми «Показать QR».")
    if result.returncode != 0:
        raise RuntimeError((result.stderr or result.stdout or "Не удалось запустить Tailscale Serve").strip())
    name = tailscale_dns_name(binary)
    if not name:
        stop_private_serve(binary)
        raise RuntimeError("Tailscale не подключён. Открой его, войди в свою сеть и повтори.")
    return "https://" + name + SERVE_PATH


def stop_private_serve(binary: str) -> None:
    subprocess.run(
        [binary, "serve", "--set-path=" + SERVE_PATH, "off"],
        capture_output=True, text=True, timeout=12, check=False,
    )


def main() -> None:
    import tkinter as tk
    from tkinter import messagebox, ttk

    root = tk.Tk()
    root.title("Jarvis — подключение компьютера")
    root.geometry("520x640")
    root.minsize(480, 560)
    store = PairingStore(app_data_dir() / "paired_devices.json")
    server = CompanionServer(store)
    server.start()
    binary = find_tailscale()
    serve_started = False

    title = ttk.Label(root, text="Jarvis для компьютера", font=("Segoe UI", 18, "bold"))
    title.pack(pady=(18, 4))
    status = tk.StringVar(value="Сначала подключи компьютер и телефон к одной сети Tailscale.")
    ttk.Label(root, textvariable=status, wraplength=460).pack(padx=18, pady=8)
    qr_label = ttk.Label(root, text="QR-код появится после защищённого подключения")
    qr_label.pack(pady=18)
    requests_box = tk.Listbox(root, height=5)
    requests_box.pack(fill="x", padx=18, pady=8)
    request_ids: list[str] = []

    def make_qr() -> None:
        nonlocal serve_started
        if not binary:
            messagebox.showinfo("Нужен Tailscale", "Установи Tailscale на компьютер и телефон, войди в одну сеть, затем нажми «Показать QR».")
            return
        try:
            endpoint = start_private_serve(binary, server.port)
            serve_started = True
            store.renew_challenge()
            payload = {
                "protocol": "jarvis-pc-pairing-v1",
                "endpoint": endpoint,
                "pairing_secret": store.challenge,
                "expires_at": int(store.challenge_expires),
                "computer_name": os.environ.get("COMPUTERNAME", "Jarvis PC"),
            }
            import qrcode
            from PIL import ImageTk
            qr = qrcode.QRCode(box_size=7, border=3)
            qr.add_data(json.dumps(payload, separators=(",", ":")))
            qr.make(fit=True)
            image = ImageTk.PhotoImage(qr.make_image(fill_color="black", back_color="white").convert("RGB"))
            qr_label.configure(image=image, text="")
            qr_label.image = image
            status.set("Защищённое соединение активно. Открой Jarvis на телефоне и отсканируй QR-код.")
        except Exception as exc:
            status.set("Не удалось запустить защищённое соединение.")
            messagebox.showerror("Ошибка подключения", str(exc))

    def refresh_requests() -> None:
        nonlocal request_ids
        current = store.pending_requests()
        request_ids = [item[0] for item in current]
        requests_box.delete(0, tk.END)
        for _, name in current:
            requests_box.insert(tk.END, "Запрос на подключение: " + name)
        root.after(1000, refresh_requests)

    def decide(allow: bool) -> None:
        selection = requests_box.curselection()
        if not selection:
            messagebox.showinfo("Нет запроса", "Сначала выбери ожидающий запрос.")
            return
        request_id = request_ids[selection[0]]
        if store.decide(request_id, allow):
            status.set("Устройство подключено." if allow else "Запрос отклонён.")


    def open_download() -> None:
        import webbrowser
        webbrowser.open(TAILSCALE_DOWNLOAD)

    buttons = ttk.Frame(root)
    buttons.pack(fill="x", padx=18, pady=8)
    ttk.Button(buttons, text="Показать QR и включить связь", command=make_qr).pack(fill="x", pady=4)
    ttk.Button(buttons, text="Разрешить выбранное устройство", command=lambda: decide(True)).pack(fill="x", pady=4)
    ttk.Button(buttons, text="Отклонить запрос", command=lambda: decide(False)).pack(fill="x", pady=4)
    ttk.Button(buttons, text="Скачать Tailscale", command=open_download).pack(fill="x", pady=4)

    ttk.Label(root, text="Подключённые устройства", font=("Segoe UI", 11, "bold")).pack(pady=(16, 4))
    device_box = tk.Listbox(root, height=4)
    device_box.pack(fill="x", padx=18, pady=4)
    device_hashes: list[str] = []

    def update_devices() -> None:
        nonlocal device_hashes
        entries = store.device_entries()
        device_hashes = [key for key, _ in entries]
        device_box.delete(0, tk.END)
        for _, name in entries:
            device_box.insert(tk.END, name)
        if not entries:
            device_box.insert(tk.END, "Пока нет подключённых устройств.")
        root.after(3000, update_devices)

    def revoke_selected() -> None:
        selection = device_box.curselection()
        if not selection or selection[0] >= len(device_hashes):
            return
        token_hash = device_hashes[selection[0]]
        if messagebox.askyesno("Отключить устройство", "Это устройство потеряет доступ к компьютеру. Продолжить?"):
            if store.revoke(token_hash):
                update_devices()

    ttk.Button(root, text="Отключить выбранное устройство", command=revoke_selected).pack(fill="x", padx=18, pady=4)

    def close() -> None:
        if serve_started and binary:
            stop_private_serve(binary)
        server.stop()
        root.destroy()

    ttk.Label(root, text="Компьютер доступен только в твоей закрытой сети Tailscale. Публичный доступ (Funnel) не включается.", wraplength=460).pack(padx=18, pady=16)
    root.protocol("WM_DELETE_WINDOW", close)
    refresh_requests()
    update_devices()
    root.mainloop()


if __name__ == "__main__":
    main()
