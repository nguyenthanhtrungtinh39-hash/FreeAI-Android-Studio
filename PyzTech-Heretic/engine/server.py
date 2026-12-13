#!/usr/bin/env python3
"""Local control bridge scaffold; not the upstream Heretic model engine."""
from http.server import BaseHTTPRequestHandler, HTTPServer
import json, os, platform, shutil

HOST = os.environ.get("PYZ_HOST", "127.0.0.1")
PORT = int(os.environ.get("PYZ_PORT", "8765"))

def info():
    return {
        "app": "PyzTech Heretic Engine Bridge",
        "version": "0.1.0",
        "python": platform.python_version(),
        "platform": platform.platform(),
        "heretic_cli": shutil.which("heretic"),
        "status": "bridge_ready",
        "processing_enabled": False,
        "note": "Connect a supported Heretic runtime on a compatible Linux/GPU host to enable model processing."
    }

class Handler(BaseHTTPRequestHandler):
    def send_json(self, code, data):
        raw = json.dumps(data, ensure_ascii=False).encode()
        self.send_response(code)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(raw)))
        self.send_header("Access-Control-Allow-Origin", "*")
        self.end_headers()
        self.wfile.write(raw)

    def do_GET(self):
        if self.path == "/health":
            self.send_json(200, info())
        else:
            self.send_json(404, {"error": "not_found"})

    def do_POST(self):
        size = int(self.headers.get("Content-Length", "0"))
        try:
            data = json.loads(self.rfile.read(size) or b"{}")
        except Exception:
            return self.send_json(400, {"error": "invalid_json"})
        if self.path == "/inspect":
            result = info()
            result["requested_model"] = str(data.get("model", ""))[:200]
            result["reason"] = "Bridge scaffold only; no model modification is executed."
            return self.send_json(200, result)
        self.send_json(404, {"error": "not_found"})

    def log_message(self, fmt, *args):
        print("[http]", fmt % args)

if __name__ == "__main__":
    print(f"PyzTech Heretic bridge at http://{HOST}:{PORT}")
    HTTPServer((HOST, PORT), Handler).serve_forever()
