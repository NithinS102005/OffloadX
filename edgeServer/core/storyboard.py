"""Build a timestamped overview of the whole clip with bounded frame sampling."""
import math

import cv2
from PIL import Image, ImageDraw


def render_storyboard(capture):
    frames = capture.get(cv2.CAP_PROP_FRAME_COUNT)
    fps = capture.get(cv2.CAP_PROP_FPS)
    if not capture.isOpened() or not math.isfinite(frames) or not math.isfinite(fps) or frames < 1 or fps <= 0:
        raise ValueError("This video could not be read. Try a standard MP4 file.")

    count = int(frames)
    sample_count = min(count, 12)
    columns = min(sample_count, 3)
    rows = (sample_count + columns - 1) // columns
    sheet = Image.new("RGB", (columns * 320, rows * 210), "#102B36")
    draw = ImageDraw.Draw(sheet)
    captured = 0
    for slot in range(sample_count):
        index = round(slot * (count - 1) / max(sample_count - 1, 1))
        capture.set(cv2.CAP_PROP_POS_FRAMES, index)
        ok, frame = capture.read()
        if not ok:
            continue
        seconds = int(index / fps)
        thumbnail = Image.fromarray(cv2.cvtColor(frame, cv2.COLOR_BGR2RGB))
        thumbnail.thumbnail((304, 174))
        x, y = (slot % columns) * 320, (slot // columns) * 210
        sheet.paste(thumbnail, (x + (320 - thumbnail.width) // 2, y + 8))
        draw.text((x + 12, y + 190), f"{seconds // 60:02}:{seconds % 60:02}", fill="white")
        captured += 1
    if not captured:
        raise ValueError("No video frames could be decoded.")
    return sheet, captured
