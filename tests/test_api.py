import os
import unittest
from unittest.mock import patch

from fastapi.testclient import TestClient
from server.main import app

client = TestClient(app)


class NoblimApiTests(unittest.TestCase):
    def setUp(self):
        for key in ("NOBLIM_API_TOKEN", "FIREBASE_SERVICE_ACCOUNT_JSON", "ONEPIPE_RUNTIME_URL", "ONEPIPE_RUNTIME_TOKEN"):
            os.environ.pop(key, None)

    def test_health_is_public(self):
        response = client.get("/health")
        self.assertEqual(response.status_code, 200)
        self.assertEqual(response.json()["status"], "ok")

    def test_capabilities_do_not_claim_media_models(self):
        response = client.get("/v1/capabilities")
        self.assertEqual(response.status_code, 200)
        body = response.json()
        self.assertEqual(body["image"]["status"], "not_implemented")
        self.assertEqual(body["audio"]["status"], "not_implemented")
        self.assertEqual(body["video"]["status"], "not_implemented")

    def test_generation_requires_bearer_authentication(self):
        response = client.post("/v1/generate", json={"prompt": "Olá"})
        self.assertEqual(response.status_code, 401)

    def test_valid_firebase_token_needs_server_credentials(self):
        response = client.post(
            "/v1/generate",
            headers={"Authorization": "Bearer firebase-id-token"},
            json={"prompt": "Olá"},
        )
        self.assertEqual(response.status_code, 503)

    def test_generation_rejects_invalid_token(self):
        os.environ["NOBLIM_API_TOKEN"] = "secret"
        response = client.post("/v1/generate", headers={"Authorization": "Bearer wrong"}, json={"prompt": "Olá"})
        self.assertEqual(response.status_code, 401)

    @patch("server.auth.verify_firebase_id_token", return_value="firebase-user")
    def test_generation_accepts_verified_firebase_identity(self, mocked_verify):
        os.environ["FIREBASE_SERVICE_ACCOUNT_JSON"] = "{}"
        os.environ["ONEPIPE_RUNTIME_URL"] = "https://onepipe.internal"
        os.environ["ONEPIPE_RUNTIME_TOKEN"] = "worker-secret"
        with patch("server.main.runtime_generate", return_value={"text": "Resposta Onepipe", "model": "onepipe"}):
            response = client.post(
                "/v1/generate",
                headers={"Authorization": "Bearer firebase-id-token"},
                json={"prompt": "Olá"},
            )
        self.assertEqual(response.status_code, 200)
        mocked_verify.assert_called_once_with("firebase-id-token")

    @patch("server.main.runtime_generate", return_value={"text": "Olá! Sou o Onepipe.", "model": "onepipe"})
    @patch("server.main.authenticate", return_value="user-123")
    def test_generation_forwards_to_configured_runtime(self, mocked_auth, mocked):
        os.environ["NOBLIM_API_TOKEN"] = "secret"
        os.environ["ONEPIPE_RUNTIME_URL"] = "https://onepipe.internal"
        os.environ["ONEPIPE_RUNTIME_TOKEN"] = "worker-secret"
        response = client.post("/v1/generate", headers={"Authorization": "Bearer secret"}, json={"prompt": "Olá"})
        self.assertEqual(response.status_code, 200)
        self.assertEqual(response.json()["text"], "Olá! Sou o Onepipe.")
        mocked.assert_called_once()
        mocked_auth.assert_called_once_with("Bearer secret")


if __name__ == "__main__":
    unittest.main()
