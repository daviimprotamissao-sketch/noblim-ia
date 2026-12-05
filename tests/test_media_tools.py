import os
import shutil
import subprocess
import tempfile
import unittest
from pathlib import Path

from fastapi.testclient import TestClient

from worker.main import app
from worker.media_tools import MediaToolError, extract_video_keyframes, prepare_audio

client = TestClient(app)
HAS_FFMPEG = bool(shutil.which("ffmpeg") and shutil.which("ffprobe"))


@unittest.skipUnless(HAS_FFMPEG, "ffmpeg/ffprobe are required for media integration tests")
class MediaToolIntegrationTests(unittest.TestCase):
    def make_audio(self, directory: str) -> bytes:
        path = Path(directory) / "tone.wav"
        subprocess.run(["ffmpeg", "-nostdin", "-v", "error", "-f", "lavfi", "-i", "sine=frequency=440:duration=1", "-ac", "2", str(path)], check=True)
        return path.read_bytes()

    def make_video(self, directory: str) -> bytes:
        path = Path(directory) / "clip.mp4"
        subprocess.run(["ffmpeg", "-nostdin", "-v", "error", "-f", "lavfi", "-i", "color=c=blue:s=320x240:d=3", "-pix_fmt", "yuv420p", "-movflags", "+faststart", str(path)], check=True)
        return path.read_bytes()

    def test_audio_is_decoded_and_normalized_to_16khz_mono(self):
        with tempfile.TemporaryDirectory() as directory:
            result = prepare_audio(self.make_audio(directory), ".wav")
        self.assertEqual(result["status"], "preprocessed")
        self.assertEqual(result["sample_rate"], 16000)
        self.assertEqual(result["channels"], 1)
        self.assertGreater(len(result["audio_base64"]), 100)
        self.assertEqual(result["speech_to_text"], "not_implemented")

    def test_video_extracts_bounded_jpeg_keyframes(self):
        with tempfile.TemporaryDirectory() as directory:
            result = extract_video_keyframes(self.make_video(directory), ".mp4")
        self.assertEqual(result["status"], "preprocessed")
        self.assertGreaterEqual(result["frame_count"], 1)
        self.assertLessEqual(result["frame_count"], 8)
        self.assertTrue(all(frame["mime_type"] == "image/jpeg" for frame in result["frames"]))
        self.assertEqual(result["video_understanding"], "not_implemented")

    def test_audio_worker_endpoint_processes_real_upload(self):
        os.environ["NOBLIM_WORKER_TOKEN"] = "integration-worker-token"
        try:
            with tempfile.TemporaryDirectory() as directory:
                audio = self.make_audio(directory)
            response = client.post(
                "/v1/media/audio/prepare",
                headers={"Authorization": "Bearer integration-worker-token"},
                files={"file": ("voice.wav", audio, "audio/wav")},
            )
            self.assertEqual(response.status_code, 200, response.text)
            self.assertEqual(response.json()["sample_rate"], 16000)
        finally:
            os.environ.pop("NOBLIM_WORKER_TOKEN", None)

    def test_video_worker_endpoint_processes_real_upload(self):
        os.environ["NOBLIM_WORKER_TOKEN"] = "integration-worker-token"
        try:
            with tempfile.TemporaryDirectory() as directory:
                video = self.make_video(directory)
            response = client.post(
                "/v1/media/video/keyframes",
                headers={"Authorization": "Bearer integration-worker-token"},
                files={"file": ("clip.mp4", video, "video/mp4")},
            )
            self.assertEqual(response.status_code, 200, response.text)
            self.assertGreaterEqual(response.json()["frame_count"], 1)
        finally:
            os.environ.pop("NOBLIM_WORKER_TOKEN", None)

    def test_rejects_empty_or_oversized_upload(self):
        with self.assertRaises(MediaToolError):
            prepare_audio(b"")
        with self.assertRaises(MediaToolError):
            prepare_audio(b"x" * (20 * 1024 * 1024 + 1))


class MediaEndpointTests(unittest.TestCase):
    def setUp(self):
        os.environ["NOBLIM_WORKER_TOKEN"] = "test-worker-token"

    def tearDown(self):
        os.environ.pop("NOBLIM_WORKER_TOKEN", None)

    def test_media_routes_require_worker_authentication(self):
        response = client.post("/v1/media/audio/prepare", files={"file": ("tone.wav", b"not-audio", "audio/wav")})
        self.assertEqual(response.status_code, 401)

    def test_media_routes_reject_oversized_upload_before_processing(self):
        response = client.post("/v1/media/audio/prepare", headers={"Authorization": "Bearer test-worker-token"}, files={"file": ("large.wav", b"x" * (20 * 1024 * 1024 + 1), "audio/wav")})
        self.assertEqual(response.status_code, 413)


if __name__ == "__main__":
    unittest.main()
