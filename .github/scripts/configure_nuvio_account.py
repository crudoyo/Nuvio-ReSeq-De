"""Configure the fork using only the public Nuvio client shipped in the original APK."""
import base64
import hashlib
import json
from pathlib import Path
import re
import sys
import zipfile

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / "scripts"))
from verify_apk_services import dex_strings, verify_backend

REFERENCE_SHA256 = "44f15a359978bd3f868a715a5cc8ccca19a969422d0faf1ce53252527384392c"
BACKEND = "https://api.nuvio.tv"
DEVICE_LOGIN = "https://nuvio.tv/link"
TV_LOGIN = "https://nuvio.tv/tv-login"


def public_anon_key(value):
    if not re.fullmatch(r"eyJ[\w-]+\.[\w-]+\.[\w-]+", value):
        return False
    payload = value.split(".")[1]
    try:
        claims = json.loads(base64.urlsafe_b64decode(payload + "=" * (-len(payload) % 4)))
    except (ValueError, TypeError):
        return False
    return (isinstance(claims, dict) and claims.get("iss") == "supabase" and
            claims.get("role") == "anon" and not claims.get("sub"))


def reference_properties(apk):
    with apk.open("rb") as stream:
        if hashlib.file_digest(stream, "sha256").hexdigest() != REFERENCE_SHA256:
            raise ValueError("Unexpected Nuvio ReSeq v1.2.1 reference APK")
    with zipfile.ZipFile(apk) as archive:
        literals = {value for entry in archive.namelist() if re.fullmatch(r"classes\d*\.dex", entry)
                    for value in dex_strings(archive.read(entry))}
    if not {BACKEND, DEVICE_LOGIN, TV_LOGIN} <= literals:
        raise ValueError("The reference APK does not contain the expected Nuvio endpoints")
    keys = [value for value in literals if public_anon_key(value)]
    if len(keys) != 1:
        raise ValueError("Expected one public Nuvio client key")
    return {
        "NUVIO_SUPABASE_URL": BACKEND,
        "NUVIO_SUPABASE_ANON_KEY": keys[0],
        "DEVICE_LOGIN_WEB_BASE_URL": DEVICE_LOGIN,
        "TV_LOGIN_WEB_BASE_URL": TV_LOGIN,
    }


if __name__ == "__main__":
    reference = Path(sys.argv[1])
    values = reference_properties(reference)
    if len(sys.argv) == 3:
        verify_backend([Path(sys.argv[2])], values, [])
        print("Verified the original public Nuvio client in the fork APK")
    else:
        Path("local.dev.properties").write_text(
            "".join(f"{key}={value}\n" for key, value in values.items()), encoding="utf-8"
        )
        print("Configured the official Nuvio endpoints and public app client")
