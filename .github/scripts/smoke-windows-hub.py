from io import BytesIO
import json
from pathlib import Path
import subprocess
from tempfile import TemporaryDirectory
import time
from urllib.error import HTTPError
from urllib.request import Request, urlopen

from PIL import Image


with TemporaryDirectory() as temp:
    binary = Path("dist/OffloadX Hub/OffloadX Hub.exe")
    with subprocess.Popen([str(binary.resolve()), "--smoke", temp]) as process:
        try:
            connection = Path(temp, "connection.json")
            error_log = Path(temp, "startup-error.txt")
            for attempt in range(90):
                if error_log.exists():
                    raise RuntimeError(error_log.read_text(encoding="utf-8"))
                if connection.exists():
                    break
                if process.poll() is not None:
                    raise RuntimeError("Packaged hub quit before startup")
                time.sleep(1)
            if not connection.exists():
                raise TimeoutError("Packaged Hub did not publish its address within 90 seconds")
            config = json.loads(connection.read_text(encoding="utf-8"))
            base = f"http://{config['address']}"
            auth = {"Authorization": f"Bearer {config['token']}"}
            try:
                urlopen(base + "/api/health/", timeout=10)
            except HTTPError as e:
                assert e.code == 401, e
            else:
                raise AssertionError("Unauthenticated request was accepted")

            image = BytesIO()
            Image.new("RGB", (2, 2), "red").save(image, format="PNG")
            boundary = "offloadx-smoke"
            body = b""
            for name, value in {"device_id": "smoke-test", "task_type": "IMAGE_GRAYSCALE", "image_mode": "UPSCALE_3X"}.items():
                body += f"--{boundary}\r\nContent-Disposition: form-data; name=\"{name}\"\r\n\r\n{value}\r\n".encode()
            body += f'--{boundary}\r\nContent-Disposition: form-data; name="file"; filename="test.png"\r\n\r\n'.encode()
            body += image.getvalue() + f"\r\n--{boundary}--\r\n".encode()
            headers = {**auth, "Content-Type": f"multipart/form-data; boundary={boundary}"}
            with urlopen(Request(base + "/api/upload/", data=body, headers=headers), timeout=20) as response:
                result = json.load(response)
            assert result["status"] == "COMPLETED", result
            with urlopen(Request(base + result["result"]["processed_url"], headers=auth), timeout=10) as response:
                with Image.open(BytesIO(response.read())) as downloaded:
                    assert downloaded.size == (6, 6)
            assert result["result"]["compute_device"] in {"Laptop CPU", "Laptop GPU (DirectML)"}
            print("Packaged Hub rejected unpaired access and upscaled and returned a paired upload.")
        finally:
            process.terminate()
