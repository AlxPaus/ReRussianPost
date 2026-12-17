from concurrent.futures import ThreadPoolExecutor
import json
import os
from pathlib import Path
import secrets
import subprocess
import time
from urllib.error import HTTPError, URLError
from urllib.request import Request, urlopen
import uuid

ROOT = Path(__file__).resolve().parents[1]
PROJECT = "posttrack-e2e-" + uuid.uuid4().hex[:12]
ENV = dict(os.environ, POSTGRES_DB="posttrack", POSTGRES_USER="posttrack",
           POSTGRES_PASSWORD="test", POSTGRES_HOST_PORT="0", APP_HOST_PORT="0",
           PICKUP_CODE_SECRET=secrets.token_hex(32))
CLIENT, OPERATOR, COURIER, STRANGER = (str(uuid.uuid4()) for _ in range(4))


def compose(*args, **kwargs):
    return subprocess.run(["docker", "compose", "--env-file", ".env.example",
                           "-p", PROJECT, "-f", "compose.yaml", "-f", "tests/compose.yaml", *args],
                          cwd=ROOT, env=ENV, check=True, text=True, **kwargs)


def app_url():
    port = compose("port", "app", "8080", capture_output=True).stdout.strip().split(":")[-1]
    return "http://127.0.0.1:" + port


def request(method, path, user=CLIENT, body=None, status=200):
    data = json.dumps(body).encode() if body is not None else None
    req = Request(base + path, data=data, method=method,
                  headers={"Content-Type": "application/json", "X-User-Id": user})
    try:
        response = urlopen(req, timeout=25)
    except HTTPError as exc:
        response = exc
    with response:
        value = json.load(response)
        expected = status if isinstance(status, tuple) else (status,)
        assert response.status in expected, (method, path, response.status, value)
        return value


def eventually(read, timeout=60):
    deadline = time.monotonic() + timeout
    while True:
        try:
            assert read()
            return
        except (AssertionError, URLError, ConnectionError):
            if time.monotonic() >= deadline:
                raise
            time.sleep(0.5)


def scenario():
    global base
    roles = [(CLIENT, "CLIENT"), (OPERATOR, "OPERATOR"), (COURIER, "COURIER"), (STRANGER, "CLIENT")]
    values = ", ".join(f"('{uid}', '{uid}@example.org', 'test', ARRAY['{role}'], 'ACTIVE', now())"
                       for uid, role in roles)
    compose("exec", "-T", "postgres", "psql", "-U", "posttrack", "-v", "ON_ERROR_STOP=1",
            input="INSERT INTO posttrack.users VALUES " + values + ";")
    parcel = dict(weightGrams=1000, lengthCm=10, widthCm=10, heightCm=10)
    tariff = {"from": "101000", "to": "190000", "parcel": parcel, "serviceLevel": "STANDARD"}
    request("POST", "/quotes", body={**tariff, "to": "000000"}, status=422)
    quote = request("POST", "/quotes", body=tariff, status=201)
    assert quote["priceMinor"] == 12000
    address = dict(region="region", city="city", addressLine="street 1", street="street", house="1")
    order = {"quoteId": quote["id"], "recipient": {"fullName": "Test User", "phone": "+79990001122"},
             "from": dict(address, postalCode="101000"), "to": dict(address, postalCode="190000")}
    request("POST", "/shipments", STRANGER, order, 403)
    shipment = request("POST", "/shipments", body=order, status=201)
    assert shipment["status"] == "CREATED"
    item = "/shipments/" + shipment["id"]
    tracking = "/tracking/" + shipment["trackingNumber"]
    timeline = tracking + "/timeline"

    def statuses():
        return [event["status"] for event in request("GET", timeline)]

    eventually(lambda: statuses() == ["CREATED"])
    request("GET", timeline, STRANGER, status=403)
    postal = request("GET", tracking + "/events")
    assert len(postal) == 1 and postal[0]["status"] == "Accepted"
    assert request("GET", tracking + "/events") == postal
    request("POST", item + "/accept", OPERATOR, {"weightGrams": 2000, "location": "A"}, 422)

    compose("stop", "postal")
    request("GET", tracking + "/events", status=502)
    compose("start", "postal")
    compose("stop", "tracking", "kafka")
    request("GET", timeline, status=(503, 504))
    compose("restart", "app")
    base = app_url() + "/api/v1"
    eventually(lambda: request("GET", tracking)["status"] == "CREATED")
    assert request("POST", item + "/accept", OPERATOR, {"weightGrams": 1000, "location": "A"})["status"] == "ACCEPTED"
    assert request("POST", item + "/send", COURIER, {"location": "B"})["status"] == "IN_TRANSIT"
    compose("start", "kafka", "tracking")
    expected = ["CREATED", "ACCEPTED", "IN_TRANSIT"]
    eventually(lambda: statuses() == expected)

    compose("exec", "-T", "postgres", "psql", "-U", "posttrack", "-v", "ON_ERROR_STOP=1",
            input=f"UPDATE posttrack.tracking_events SET published_at = NULL WHERE shipment_id = '{shipment['id']}';")
    available = "/storage-cells/available/190000"
    request("GET", available, CLIENT, status=403)
    request("POST", "/storage-cells", OPERATOR, {"postOffice": "101000", "rack": 1, "shelf": 2, "cell": 3}, 201)
    request("GET", available, OPERATOR, status=404)
    cell = request("POST", "/storage-cells", OPERATOR, {"postOffice": "190000", "rack": 1, "shelf": 2, "cell": 3}, 201)
    assert request("GET", available, OPERATOR)["id"] == cell["id"]
    request("PUT", item + "/storage-cell", OPERATOR, {"cellId": cell["id"]})
    request("GET", available, OPERATOR, status=404)
    pickup = request("POST", item + "/pickup-code", OPERATOR, status=201)
    request("POST", item + "/deliver", OPERATOR, {"code": "wrong"}, 422)
    assert request("POST", item + "/deliver", OPERATOR, pickup)["delivered"]
    assert request("GET", available, OPERATOR)["id"] == cell["id"]
    eventually(lambda: statuses() == expected + ["READY_FOR_PICKUP", "DELIVERED"])
    events = request("GET", timeline)
    assert len({event["id"] for event in events}) == 5
    assert all(event["expectedDeliveryDate"] == shipment["expectedDeliveryDate"] for event in events)
    with ThreadPoolExecutor(max_workers=1) as executor:
        pending = executor.submit(request, "POST", "/quotes", CLIENT, {**tariff, "to": "190001"}, 201)
        eventually(lambda: "Waiting on in-flight tariff" in compose("logs", "postal", capture_output=True).stdout)
        compose("stop", "app")
        assert pending.result()["priceMinor"] == 12000
    print("PASS: quote, shipment, tracking, outage recovery, pickup and graceful shutdown", flush=True)


if __name__ == "__main__":
    try:
        compose("up", "--build", "-d")
        base = app_url()
        eventually(lambda: request("GET", "/health/ready")["status"] == "UP")
        base += "/api/v1"
        scenario()
    except Exception:
        compose("logs", "--tail=60", "app", "tracking", "postal", "kafka")
        raise
    finally:
        compose("down", "--volumes", "--remove-orphans", "--rmi", "local")
