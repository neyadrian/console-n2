from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer


class Redirecionamento(BaseHTTPRequestHandler):
    def do_GET(self):
        self.send_response(302)
        self.send_header("Location", "https://console.empresa.test:8443/dashboard")
        self.send_header("Cache-Control", "no-store")
        self.send_header("Content-Length", "0")
        self.end_headers()

    do_HEAD = do_GET


if __name__ == "__main__":
    ThreadingHTTPServer(("127.0.0.1", 8080), Redirecionamento).serve_forever()
