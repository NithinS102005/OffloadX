"""Start the bundled Windows hub and display its phone pairing code."""
import argparse
import json
import os
from pathlib import Path
import secrets
import socket
import sys
import traceback
from threading import Thread
from urllib.parse import urlencode


def local_address():
    with socket.socket(socket.AF_INET, socket.SOCK_DGRAM) as probe:
        try:
            probe.connect(("192.0.2.1", 80))
            return probe.getsockname()[0]
        except OSError:
            return "127.0.0.1"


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

    host = "127.0.0.1" if args.smoke else local_address()
    server = create_server(get_wsgi_application(), host=host, port=0 if args.smoke else 8000)
    address = f"{host}:{server.effective_port}"
    payload = "offloadx://pair?" + urlencode({"address": address, "token": token})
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
    status = "Ready to pair" if host != "127.0.0.1" else "Connect to Wi-Fi and reopen the Hub"
    ttk.Label(frame, text=status).pack()
    ttk.Label(frame, text=address).pack(pady=6)
    image = ImageTk.PhotoImage(qrcode.make(payload).get_image().convert("RGB"))
    ttk.Label(frame, image=image).pack()
    ttk.Label(frame, text="On your phone, open Upload and tap Pair with laptop.").pack()
    ttk.Label(frame, text="Keep this window open while sending files.").pack(pady=6)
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
