#!/usr/bin/env python3
"""Upload an App Bundle to Google Play. Usage: play-upload.py BUNDLE TRACK

Reads the service account key from PLAY_SERVICE_ACCOUNT_JSON. The app must already exist in Play Console.
"""
import base64, json, os, subprocess, sys, time, urllib.error, urllib.parse, urllib.request

PACKAGE = "app.signals.cryptodesk"
HOST = "https://androidpublisher.googleapis.com"
PATH = f"/androidpublisher/v3/applications/{PACKAGE}/edits"


class PlayError(Exception):
    pass


def b64(data):
    return base64.urlsafe_b64encode(data).rstrip(b"=")


def token(key):
    now = int(time.time())
    claims = {"iss": key["client_email"], "scope": "https://www.googleapis.com/auth/androidpublisher",
              "aud": "https://oauth2.googleapis.com/token", "iat": now, "exp": now + 900}
    message = b64(b'{"alg":"RS256","typ":"JWT"}') + b"." + b64(json.dumps(claims).encode())
    # A pipe keeps the private key off the disk and out of the process list.
    read, write = os.pipe()
    os.write(write, key["private_key"].encode())
    os.close(write)
    signature = subprocess.run(["openssl", "dgst", "-sha256", "-sign", f"/dev/fd/{read}"], input=message,
                               capture_output=True, pass_fds=(read,), check=True).stdout
    form = urllib.parse.urlencode({"grant_type": "urn:ietf:params:oauth:grant-type:jwt-bearer",
                                   "assertion": (message + b"." + b64(signature)).decode()}).encode()
    with urllib.request.urlopen("https://oauth2.googleapis.com/token", form, timeout=30) as response:
        return json.load(response)["access_token"]


def main(bundle, track):
    auth = token(json.loads(os.environ["PLAY_SERVICE_ACCOUNT_JSON"]))

    def call(method, path, body=None, prefix="", kind="application/json"):
        data = body if isinstance(body, (bytes, type(None))) else json.dumps(body).encode()
        request = urllib.request.Request(HOST + prefix + PATH + path, data, method=method,
                                         headers={"Authorization": f"Bearer {auth}", "Content-Type": kind})
        try:
            with urllib.request.urlopen(request, timeout=120) as response:
                return json.loads(response.read() or b"{}")
        except urllib.error.HTTPError as error:
            raise PlayError(f"{method} {path or '/'}: {error.code} {error.read().decode()}") from None

    def release(status):
        edit = call("POST", "", {})["id"]
        with open(bundle, "rb") as file:
            code = call("POST", f"/{edit}/bundles?uploadType=media", file.read(), "/upload", "application/octet-stream")["versionCode"]
        call("PUT", f"/{edit}/tracks/{track}", {"track": track, "releases": [{"versionCodes": [str(code)], "status": status}]})
        call("POST", f"/{edit}:commit", b"")
        print(f"Version code {code} is on the {track} track with status {status}.")

    try:
        release("completed")
    except PlayError as error:
        # Google accepts only draft releases until the app's Console setup is finished.
        if "draft app" not in str(error):
            raise
        release("draft")


if __name__ == "__main__":
    try:
        main(*sys.argv[1:])
    except PlayError as error:
        sys.exit(str(error))
