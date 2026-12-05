"""Firebase ID-token authentication for the Android client and optional service tokens."""
import hmac
import json
import os


class AuthenticationConfigurationError(RuntimeError):
    pass


class InvalidBearerToken(RuntimeError):
    pass


def verify_firebase_id_token(token: str) -> str:
    raw_credentials = os.getenv("FIREBASE_SERVICE_ACCOUNT_JSON", "").strip()
    if not raw_credentials:
        raise AuthenticationConfigurationError(
            "Firebase Admin credentials are not configured on the server"
        )
    try:
        import firebase_admin
        from firebase_admin import auth, credentials
    except ImportError as exc:
        raise AuthenticationConfigurationError(
            "Firebase Admin SDK is not installed"
        ) from exc

    try:
        try:
            app = firebase_admin.get_app("noblim-api")
        except ValueError:
            service_account = json.loads(raw_credentials)
            app = firebase_admin.initialize_app(
                credentials.Certificate(service_account), name="noblim-api"
            )
    except Exception as exc:
        # Do not expose credential contents or initialization details to clients.
        raise AuthenticationConfigurationError(
            "Firebase Admin authentication could not be initialized"
        ) from exc

    try:
        claims = auth.verify_id_token(token, app=app, check_revoked=True)
    except Exception as exc:
        raise InvalidBearerToken("Invalid Firebase ID token") from exc
    uid = claims.get("uid") or claims.get("sub")
    if not isinstance(uid, str) or not uid:
        raise InvalidBearerToken("Firebase token has no user identity")
    return uid


def authenticate(authorization: str | None) -> str:
    if not authorization or not authorization.startswith("Bearer "):
        raise InvalidBearerToken("Missing bearer token")
    token = authorization[7:].strip()
    if not token:
        raise InvalidBearerToken("Empty bearer token")

    service_token = os.getenv("NOBLIM_API_TOKEN", "").strip()
    if service_token and hmac.compare_digest(token, service_token):
        return "service"
    if service_token and not os.getenv("FIREBASE_SERVICE_ACCOUNT_JSON", "").strip():
        raise InvalidBearerToken("Invalid bearer token")
    return verify_firebase_id_token(token)
