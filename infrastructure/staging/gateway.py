"""Private test gateway. The database, Spring port and local outbox are never public."""
import hmac
import http.client
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import os
import re
from urllib.parse import urlsplit

PASS_IN = {"content-type", "accept", "cookie", "x-csrf-token", "x-xsrf-token"}
PASS_OUT = {"content-type", "set-cookie", "content-disposition"}
MAX_BODY = 1024 * 1024
CAP = 8 * 1024 * 1024
UNAVAILABLE = {"forgot-password", "reset-password", "activate"}

class Gateway(BaseHTTPRequestHandler):
    server_version = "CampusRide-Staging"
    sys_version = ""

    def log_message(self, *args):
        # No URL parameters, cookies or account identifiers in host logs.
        pass

    def result(self, status, payload):
        self.send_response(status)
        self.send_header("Content-Type", "application/json")
        self.send_header("Cache-Control", "no-store")
        self.send_header("Content-Length", str(len(payload)))
        self.end_headers()
        if self.command != "HEAD":
            self.wfile.write(payload)

    def do_GET(self): self.relay()
    def do_HEAD(self): self.relay()
    def do_POST(self): self.relay()
    def do_PATCH(self): self.relay()
    def do_PUT(self): self.relay()
    def do_DELETE(self): self.relay()

    def relay(self):
        u = urlsplit(self.path)
        gateway_health = u.path == "/healthz" and not u.query and self.command in {"GET", "HEAD"}
        if not gateway_health:
            values = self.headers.get_all("X-CampusRide-Staging-Key", [])
            key = values[0] if len(values) == 1 else ""
            if not hmac.compare_digest(key.encode("utf-8"), os.environ["CR_STAGING_PROXY_KEY"].encode("ascii")):
                self.result(404, b'{"code":"NOT_FOUND"}')
                return
            if not re.fullmatch(r"/api/v1/[A-Za-z0-9/_-]+", u.path) or u.scheme or u.netloc or u.fragment:
                self.result(404, b'{"code":"NOT_FOUND"}')
                return
            if "/auth/" in u.path and u.path.rsplit("/", 1)[-1] in UNAVAILABLE:
                self.result(404, b'{"code":"STAGING_RECOVERY_DISABLED"}')
                return
        size = self.headers.get("Content-Length", "0")
        if self.headers.get("Transfer-Encoding") or not re.fullmatch(r"[0-9]{1,8}", size) or int(size) > MAX_BODY:
            self.result(413, b'{"code":"INVALID_BODY_SIZE"}')
            return
        upstream = http.client.HTTPConnection("127.0.0.1", 8080, timeout=12)
        try:
            if gateway_health:
                upstream.request("GET", "/actuator/health")
            else:
                headers = {k: v for k, v in self.headers.items() if k.lower() in PASS_IN}
                headers["X-Forwarded-Proto"] = "https"
                upstream.request(self.command, self.path, self.rfile.read(int(size)) if int(size) else None, headers)
            response = upstream.getresponse()
            if gateway_health:
                self.result(200 if response.status == 200 else 503, b'{"ready":true}' if response.status == 200 else b'{"ready":false}')
                return
            payload = response.read(CAP + 1)
            if len(payload) > CAP:
                self.result(502, b'{"code":"RESPONSE_LIMIT"}')
                return
            self.send_response(response.status)
            for k, v in response.getheaders():
                if k.lower() in PASS_OUT:
                    self.send_header(k, v)
            self.send_header("Cache-Control", "no-store")
            self.send_header("Content-Length", str(len(payload)))
            self.end_headers()
            if self.command != "HEAD":
                self.wfile.write(payload)
        except (OSError, http.client.HTTPException):
            self.close_connection = True
        finally:
            upstream.close()

if __name__ == "__main__":
    ThreadingHTTPServer(("0.0.0.0", int(os.environ.get("PORT", "10000"))), Gateway).serve_forever()
