"""Exercise a disposable local Compose demo. This creates a user and cancelled bookings."""
import json
import secrets
import sys
import time
from urllib.error import HTTPError, URLError
from urllib.request import Request, urlopen

port = int(sys.argv[1]) if len(sys.argv) > 1 else 8080
base = f"http://127.0.0.1:{port}"
api = "/api/v1"


def request(path, method="GET", body=None, token=None, expected=200):
    headers = {"Content-Type": "application/json"}
    if token:
        headers["Authorization"] = "Bearer " + token
    data = json.dumps(body).encode() if body is not None else None
    try:
        response = urlopen(Request(base + path, data, headers, method=method), timeout=10)
    except HTTPError as exc:
        response = exc
    with response:
        if response.status != expected:
            raise RuntimeError(f"{method} {path}: expected {expected}, got {response.status}")
        if expected < 400 and "json" in response.headers.get_content_type():
            return json.load(response)


for attempt in range(90):
    try:
        health = request("/actuator/health")
        break
    except (URLError, RuntimeError, OSError):
        if attempt == 89:
            raise
        time.sleep(2)

if health.get("status") != "UP" or set(health) - {"status", "groups"}:
    raise RuntimeError("Expected UP without component details")
request("/actuator/env", expected=401)
request("/swagger-ui/index.html")
if api + "/bookings" not in request("/v3/api-docs")["paths"]:
    raise RuntimeError("Missing booking documentation")
request(api + "/bookings/my-bookings", expected=401)
# The server can answer health checks before the demo runner commits.
for _ in range(15):
    shows = request(api + "/showtimes")["content"]
    if shows:
        break
    time.sleep(1)
else:
    raise RuntimeError("No demo showtimes found")
show = shows[0]
seats = request(api + "/seats?hallId=" + str(show["hallId"]))
if len(seats) != 12:
    raise RuntimeError("Unexpected demo seat count")
credentials = {"email": secrets.token_hex(10) + "@example.com", "password": secrets.token_hex(16)}
request(api + "/auth/register", "POST", dict(credentials, fullName="Demo Test",
        phone="0" + str(secrets.randbelow(10**9)).zfill(9)), expected=201)
jwt = request(api + "/auth/login", "POST", credentials)["accessToken"]
request(api + "/genres", "POST", {"name": "Restricted"}, jwt, 403)
booking = {"showtimeId": show["id"], "seatIds": [seats[0]["id"]]}
for _ in range(2):
    saved = request(api + "/bookings", "POST", booking, jwt, 201)
    request(api + "/bookings/" + str(saved["id"]) + "/cancel", "PATCH", token=jwt)
print("OK: health, Swagger, auth, permissions, booking, cancellation and rebooking")
