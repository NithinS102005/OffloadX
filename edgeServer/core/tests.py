from io import BytesIO
from tempfile import TemporaryDirectory
from unittest.mock import patch
from uuid import UUID

from django.core.files.uploadedfile import SimpleUploadedFile
from django.test import override_settings
from PIL import Image
from rest_framework.test import APITestCase

from .models import ComputeTask


class FileComputeTests(APITestCase):
    def setUp(self):
        super().setUp()
        media = TemporaryDirectory()
        self.addCleanup(media.cleanup)
        settings = override_settings(MEDIA_ROOT=media.name)
        settings.enable()
        self.addCleanup(settings.disable)

    def upload(self, endpoint, size=(2, 2), **options):
        image = BytesIO()
        Image.new('RGB', size, 'red').save(image, format='PNG')
        return self.client.post(endpoint, {
            'device_id': 'test-device',
            'task_type': 'IMAGE_GRAYSCALE',
            'file': SimpleUploadedFile('sample.png', image.getvalue(), 'image/png'),
            **options,
        }, format='multipart')

    @override_settings(DEBUG=False)
    def test_results_are_downloadable_and_counted_by_tier(self):
        for endpoint in ('/api/upload/', '/api/cloud/upload/'):
            with self.subTest(endpoint=endpoint):
                response = self.upload(endpoint)
                self.assertEqual(response.status_code, 200)
                result = response.json()['result']
                self.assertEqual(result['status'], 'success')
                self.assertTrue(result['processed_url'].endswith('.jpg'))
                download = self.client.get(result['processed_url'])
                self.addCleanup(download.close)
                self.assertEqual(download.status_code, 200)
                self.assertEqual(download['Content-Type'], 'image/jpeg')
                output = BytesIO(b''.join(download.streaming_content))
                with Image.open(output) as image:
                    self.assertEqual(image.size, (2, 2))

        report = self.client.get('/api/report/').json()
        self.assertEqual(report['hub']['task_count'], 1)
        self.assertEqual(report['cloud']['task_count'], 1)

    def test_processing_error_is_persisted_and_excluded_from_report(self):
        error = {'status': 'error', 'error_caught': 'Cannot process this file'}
        endpoints = (
            ('/api/upload/', 'process_compute_task', {'result': error}),
            ('/api/cloud/upload/', 'simulate_cloud_image', error),
        )
        for endpoint, function, returned in endpoints:
            with self.subTest(endpoint=endpoint), patch(f'core.views.{function}', return_value=returned):
                response = self.upload(endpoint)
                self.assertEqual(response.status_code, 500)
                body = response.json()
                self.assertEqual(body['status'], 'FAILED')
                self.assertEqual(body['error'], 'Cannot process this file')
                task = ComputeTask.objects.get(pk=UUID(body['task_id']))
                self.assertEqual(task.status, 'FAILED')
                self.assertIsNotNone(task.completed_at)

        report = self.client.get('/api/report/').json()
        self.assertEqual(report['hub']['task_count'], 0)
        self.assertEqual(report['cloud']['task_count'], 0)

    def test_upscale_rejects_dimensions_too_large_for_jpeg_before_inference(self):
        with patch("core.upscale._session") as session:
            response = self.upload("/api/upload/", size=(24000, 1), image_mode="UPSCALE_3X")
        self.assertEqual(response.json()["status"], "FAILED")
        self.assertIn("21,833 pixels", response.json()["error"])
        session.assert_not_called()

    def test_storyboard_returns_a_downloadable_contact_sheet(self):
        from pathlib import Path

        import cv2
        import numpy as np

        with TemporaryDirectory() as temp:
            clip = Path(temp) / "sample.avi"
            writer = cv2.VideoWriter(str(clip), cv2.VideoWriter_fourcc(*"MJPG"), 5, (32, 24))
            self.assertTrue(writer.isOpened())
            try:
                for shade in range(16):
                    writer.write(np.full((24, 32, 3), shade * 16, dtype=np.uint8))
            finally:
                writer.release()
            response = self.client.post("/api/upload/", {
                "device_id": "test-device",
                "task_type": "IMAGE_GRAYSCALE",
                "video_mode": "STORYBOARD",
                "file": SimpleUploadedFile("sample.avi", clip.read_bytes(), "video/x-msvideo"),
            }, format="multipart")

        self.assertEqual(response.status_code, 200, response.json())
        result = response.json()["result"]
        self.assertEqual(result["frames_sampled"], 12)
        download = self.client.get(result["processed_url"])
        self.addCleanup(download.close)
        self.assertEqual(download.status_code, 200)
        with Image.open(BytesIO(b"".join(download.streaming_content))) as sheet:
            self.assertEqual(sheet.size, (960, 840))
