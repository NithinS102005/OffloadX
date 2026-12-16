"""Start the bundled Windows hub and display its phone pairing code."""
import argparse
import json
import os
from pathlib import Path
import secrets
import shutil
import subprocess
import sys
import traceback
from queue import Empty, SimpleQueue
from threading import Thread
from urllib.parse import urlencode


def tailscale_address():
    cli = shutil.which("tailscale") or Path(os.environ["ProgramFiles"]) / "Tailscale" / "tailscale.exe"
    kwargs = {"capture_output": True, "text": True, "timeout": 20}
    if os.name == "nt":
        kwargs["creationflags"] = subprocess.CREATE_NO_WINDOW
    try:
        result = subprocess.run([cli, "status", "--json"], **kwargs)
        status = json.loads(result.stdout)
        if status.get("BackendState") != "Running":
            return "", "Sign in to Tailscale on this laptop, then retry."
        name = status["Self"]["DNSName"].rstrip(".")
        if not name:
            return "", "Enable MagicDNS in Tailscale, then retry."
        result = subprocess.run(
            [cli, "serve", "--bg", "--https=8443", "http://127.0.0.1:8000"], **kwargs
        )
        if result.returncode:
            return "", "Enable HTTPS certificates in the Tailscale DNS settings, then retry."
        return f"https://{name}:8443", "Ready to pair privately"
    except (OSError, ValueError, KeyError, subprocess.TimeoutExpired):
        return "", "Install and connect Tailscale, then retry."


def configure_hub(data):
    data.mkdir(parents=True, exist_ok=True)
    key_file = data / "pairing-key"
    if not key_file.is_file():
        key_file.write_text(secrets.token_urlsafe(32), encoding="ascii")
    token = key_file.read_text(encoding="ascii").strip()
    os.environ.update(
        DJANGO_SETTINGS_MODULE="offloadx_server.settings",
        DJANGO_SECRET_KEY=secrets.token_hex(32),
        OFFLOADX_HUB_TOKEN=token,
        OFFLOADX_DATA_DIR=str(data),
        SERVE_LOCAL_MEDIA="true",
        DEBUG="false",
    )
    return token


def launch():
    import tkinter as tk
    from tkinter import ttk

    import django
    from django.core.management import call_command
    from django.core.wsgi import get_wsgi_application
    from waitress import create_server
    import qrcode
    from PIL import ImageTk

    parser = argparse.ArgumentParser()
    parser.add_argument("--smoke", type=Path)
    args = parser.parse_args()
    data = args.smoke or Path(os.environ["LOCALAPPDATA"]) / "OffloadX"
    token = configure_hub(data)
    django.setup()
    call_command("migrate", interactive=False, verbosity=0)

    host = "127.0.0.1"
    server = create_server(get_wsgi_application(), host=host, port=0 if args.smoke else 8000)
    address = f"{host}:{server.effective_port}"
    if args.smoke:
        (data / "connection.json").write_text(
            json.dumps({"address": address, "token": token}), encoding="utf-8"
        )
        server.run()
        return

    window = tk.Tk()
    window.title("OffloadX Hub")
    window.resizable(False, False)
    frame = ttk.Frame(window, padding=24)
    frame.pack()
    ttk.Label(frame, text="OffloadX Hub", font=("Segoe UI", 18, "bold")).pack(pady=(0, 10))
    status = ttk.Label(frame, text="Connecting to Tailscale…", wraplength=320)
    status.pack()
    qr = ttk.Label(frame)
    qr.pack(pady=10)

    results = SimpleQueue()

    def probe():
        results.put(tailscale_address())

    def show_result():
        try:
            origin, message = results.get_nowait()
        except Empty:
            window.after(100, show_result)
            return
        retry.state(["!disabled"])
        status.configure(text=message)
        if origin:
            payload = "offloadx://pair?" + urlencode({"address": origin, "token": token})
            qr.image = ImageTk.PhotoImage(qrcode.make(payload).get_image().convert("RGB"))
            qr.configure(image=qr.image)
            retry.configure(text="Refresh pairing")
        else:
            qr.configure(image="")
            retry.configure(text="Retry Tailscale connection")

    def refresh():
        retry.state(["disabled"])
        status.configure(text="Connecting to Tailscale…")
        Thread(target=probe, daemon=True).start()
        window.after(100, show_result)

    retry = ttk.Button(frame, text="Retry Tailscale connection", command=refresh)
    retry.pack()
    ttk.Label(frame, text="On your phone, tap Pair with laptop in OffloadX.").pack(pady=6)
    ttk.Label(frame, text="Keep the Hub open while jobs are running.").pack()
    window.after(100, refresh)
    ttk.Button(frame, text="Stop Hub", command=window.destroy).pack(pady=(10, 0))
    Thread(target=server.run, daemon=True).start()
    try:
        window.mainloop()
    finally:
        server.close()


if __name__ == "__main__":
    if sys.stdout is None:
        sys.stdout = open(os.devnull, 'w')
    if sys.stderr is None:
        sys.stderr = open(os.devnull, 'w')
    try:
        launch()
    except Exception as error:
        if "--smoke" in sys.argv:
            folder = Path(sys.argv[sys.argv.index("--smoke") + 1])
            folder.mkdir(parents=True, exist_ok=True)
            (folder / "startup-error.txt").write_text(traceback.format_exc(), encoding="utf-8")
            sys.exit(1)
        from tkinter import messagebox
        messagebox.showerror("OffloadX Hub", f"Could not start the hub.\n{error}")
