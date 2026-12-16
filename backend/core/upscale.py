"""Run the ONNX Model Zoo sub-pixel CNN on overlapping luminance tiles."""
from functools import lru_cache
from pathlib import Path
from threading import Lock

import numpy as np
from PIL import Image


_MODEL = Path(__file__).resolve().parent.parent / "models" / "super-resolution-10.onnx"
_TILE, _PAD, _SCALE = 224, 8, 3
_JPEG_MAX_DIMENSION = 65_500
_LOCK = Lock()


@lru_cache(maxsize=1)
def _session():
    import onnxruntime as ort

    if not _MODEL.is_file():
        raise RuntimeError("The upscaling model is missing. Reinstall the packaged OffloadX Hub.")
    if "DmlExecutionProvider" in ort.get_available_providers():
        try:
            options = ort.SessionOptions()
            options.enable_mem_pattern = False
            options.execution_mode = ort.ExecutionMode.ORT_SEQUENTIAL
            options.add_session_config_entry("session.disable_cpu_ep_fallback", "1")
            session = ort.InferenceSession(str(_MODEL), sess_options=options, providers=["DmlExecutionProvider"])
            if "DmlExecutionProvider" in session.get_providers():
                return session
        except Exception:
            # ONNX Runtime raises provider-specific exceptions when DirectML cannot load the model.
            pass
    return ort.InferenceSession(str(_MODEL), providers=["CPUExecutionProvider"])


def upscale_image(image):
    width, height = image.size
    if width * height > 4_000_000:
        raise ValueError("Choose a photo of 4 megapixels or less for 3× upscaling.")
    if max(width, height) * _SCALE > _JPEG_MAX_DIMENSION:
        raise ValueError("Choose a photo no wider or taller than 21,833 pixels for 3× JPEG output.")
    y, cb, cr = image.convert("YCbCr").split()
    channel = np.asarray(y)
    output = np.empty((height * _SCALE, width * _SCALE), dtype=np.uint8)
    step = _TILE - 2 * _PAD
    padded = np.pad(channel, ((_PAD, _TILE), (_PAD, _TILE)), mode="edge")

    with _LOCK:
        session = _session()
        name = session.get_inputs()[0].name
        for top in range(0, height, step):
            for left in range(0, width, step):
                tile = padded[top:top + _TILE, left:left + _TILE].astype(np.float32) / 255
                result = session.run(None, {name: tile[None, None]})[0][0, 0]
                rows = min(step, height - top) * _SCALE
                cols = min(step, width - left) * _SCALE
                pad = _PAD * _SCALE
                crop = result[pad:pad + rows, pad:pad + cols]
                y0, x0 = top * _SCALE, left * _SCALE
                output[y0:y0 + rows, x0:x0 + cols] = np.clip(crop * 255, 0, 255).astype(np.uint8)

    luminance = Image.fromarray(output)
    chroma = [channel.resize(luminance.size, Image.Resampling.BICUBIC) for channel in (cb, cr)]
    device = "Laptop GPU (DirectML)" if "DmlExecutionProvider" in session.get_providers() else "Laptop CPU"
    return Image.merge("YCbCr", (luminance, *chroma)).convert("RGB"), device
