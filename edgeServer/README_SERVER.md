# Run the OffloadX hub from source

For the packaged Windows Hub and QR pairing, use the [download and setup guide](../README.md#install-the-alpha). This page covers development.

The hub is a Django REST API for local development and LAN testing. Use it on a trusted network. Python 3.12 is the reference setup.

```sh
cd backend
python -m venv venv
```

Activate your environment with `venv\Scripts\activate` on Windows or `source venv/bin/activate` on macOS/Linux, then run these commands.

```sh
python -m pip install -r requirements.txt
python manage.py migrate
python run_server.py
```

The launcher prints a LAN URL such as `http://192.168.1.5:8000/`. On Android, open **Profile → Laptop connection → Development server**, enter the LAN URL, and tap **Save**. Then select **Manual → Laptop** in Upload to test the server. Test it by opening `/api/health/` from the phone. For revisions without the local media route, set `DEBUG=true` in the local `backend/.env` file before starting the hub to enable result downloads.


## API

| Method | Route | Purpose |
| --- | --- | --- |
| GET | `/api/health/` | Check hub availability |
| GET | `/api/system-info/` | Read hub hardware and OS details |
| POST | `/api/compute/` | Run a JSON compute task |
| POST | `/api/upload/` | Process a multipart upload |
| POST | `/api/cloud/compute/` | Run a JSON task with simulated cloud latency |
| POST | `/api/cloud/upload/` | Process a file with simulated cloud latency |
| GET | `/api/status/<task_id>/` | Look up a recorded task |
| GET | `/api/report/` | Compare server-side timing by tier |

Send `device_id`, `task_type` and `data` for JSON computation. Send `device_id`, `task_type=IMAGE_GRAYSCALE` and `file` for multipart uploads. The optional fields `image_mode`, `pdf_mode`, `text_mode` and `video_mode` select processing. When an output file is generated, the response includes its URL under `result.processed_url`.
