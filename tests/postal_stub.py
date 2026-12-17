import json
import time
import uuid
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, urlsplit


class PostalHandler(BaseHTTPRequestHandler):
    def reply(self, body, status=200):
        data = json.dumps(body).encode()
        self.send_response(status)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def do_POST(self):
        body = json.loads(self.rfile.read(int(self.headers["Content-Length"])))
        if self.path == "/1.0/tariff":
            if body["index-to"] == "190001":
                print("Waiting on in-flight tariff", flush=True)
                time.sleep(4)
            if body["index-to"] == "190002":
                time.sleep(5)
                return self.reply({}, 503)
            if body["index-to"] == "000000":
                return self.reply({}, 422)
            return self.reply({"total-rate": 10000, "total-vat": 2000, "delivery-time": {"max-days": 3}})
        if self.path == "/1.0/user/shipment" and body == [1]:
            return self.reply({})
        self.reply({}, 404)

    def do_PUT(self):
        if self.path == "/1.0/user/backlog":
            order, = json.loads(self.rfile.read(int(self.headers["Content-Length"])))
            self.server.orders.add(order["order-num"])
            return self.reply({"result-ids": [1]})
        self.reply({}, 404)

    def do_GET(self):
        url = urlsplit(self.path)
        params = parse_qs(url.query)
        if url.path == "/1.0/shipment/search" and params["query"][0] in self.server.orders:
            order = params["query"][0]
            barcode = f"{uuid.UUID(order).int % 10**14:014d}"
            return self.reply([{"order-num": order, "barcode": barcode}])
        if url.path == "/tracking/api/external/v1/info":
            barcode = params["barcodeList"][0]
            operation = {"date": "2026-01-01T12:00:00Z", "humanStatus": "Accepted",
                         "operationType": 1, "operationAttr": 1, "cityName": "Moscow"}
            return self.reply({"barcode": barcode, "trackingItemOperationGroupStatuses":
                [{"originTrackingHistoryItems": [operation]}]})
        self.reply({}, 404)


server = ThreadingHTTPServer(("0.0.0.0", 8000), PostalHandler)
server.orders = set()
server.serve_forever()
