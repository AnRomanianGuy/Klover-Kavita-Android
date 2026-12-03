"""Minimal fake AniList for trying Klover's tracking without an AniList account or a registered app.

    python fake_anilist.py [--port 5099]

Build the app against it with -PkloverAnilistId=1 -PkloverAnilistUrl=http://10.0.2.2:5099 (the emulator's address for the PC).
The sign-in page (/auth) sends the browser straight back to klover://anilist-auth with a made-up token, like AniList does
after the person agrees. The API answers the few GraphQL calls the app makes and keeps the list in memory; GET /state shows
it, and every write is printed.
"""
import argparse
import json
import re
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlparse

TOKEN = "fake-token"
# names that match the fake Kavita server's series, plus a pair that cannot be told apart by title
CATALOG = [
    {"id": 101, "title": {"romaji": "Clover Fields", "english": None, "native": None}, "synonyms": [], "chapters": None, "volumes": None},
    {"id": 102, "title": {"romaji": "Moonlit Archive", "english": "Moonlit Archive", "native": None}, "synonyms": ["Tsuki no Kiroku"], "chapters": 12, "volumes": 3},
    {"id": 103, "title": {"romaji": "Paper Lanterns", "english": None, "native": None}, "synonyms": [], "chapters": None, "volumes": None},
    {"id": 104, "title": {"romaji": "Paper Lanterns", "english": None, "native": None}, "synonyms": [], "chapters": 30, "volumes": None},
    {"id": 105, "title": {"romaji": "The Last Lighthouse", "english": None, "native": None}, "synonyms": [], "chapters": 40, "volumes": 5},
]
for media in CATALOG:
    media["coverImage"] = {"large": None}
    media["format"] = "MANGA"

entries = {}
next_entry = [1]


def entry_json(media_id):
    e = entries.get(media_id)
    if e is None:
        return None
    return {k: e[k] for k in ("id", "status", "progress", "progressVolumes", "score")}


def media_json(media, with_entry=False):
    out = dict(media)
    if with_entry:
        out["mediaListEntry"] = entry_json(media["id"])
    return out


class Handler(BaseHTTPRequestHandler):
    def log_message(self, fmt, *args):
        pass

    def _send(self, code, body, headers=None):
        data = json.dumps(body).encode()
        self.send_response(code)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(data)))
        for k, v in (headers or {}).items():
            self.send_header(k, v)
        self.end_headers()
        self.wfile.write(data)

    def do_GET(self):
        path = urlparse(self.path).path
        if path == "/auth":
            self.send_response(302)
            self.send_header("Location", f"klover://anilist-auth#access_token={TOKEN}&token_type=Bearer&expires_in=31536000")
            self.send_header("Content-Length", "0")
            self.end_headers()
            print("sign-in page opened, sent the browser back to the app", flush=True)
        elif path == "/state":
            self._send(200, entries)
        else:
            self._send(404, {"error": "not found"})

    def do_POST(self):
        length = int(self.headers.get("Content-Length", "0"))
        body = json.loads(self.rfile.read(length) or b"{}")
        query = body.get("query", "")
        variables = body.get("variables") or {}
        authed = self.headers.get("Authorization") == f"Bearer {TOKEN}"
        needs_auth = "Viewer" in query or "SaveMediaListEntry" in query or "DeleteMediaListEntry" in query or "mediaListEntry" in query
        if needs_auth and not authed:
            self._send(400, {"errors": [{"message": "Invalid token", "status": 400}], "data": None})
            return
        if "Viewer" in query:
            self._send(200, {"data": {"Viewer": {"id": 7, "name": "fake_reader"}}})
        elif "Page(" in query:
            text = re.sub(r"[^a-z0-9]+", "", str(variables.get("s", "")).lower())
            found = [m for m in CATALOG if text and text in re.sub(r"[^a-z0-9]+", "", (m["title"]["romaji"] or "").lower())]
            print(f"search {variables.get('s')!r}: {[m['id'] for m in found]}", flush=True)
            self._send(200, {"data": {"Page": {"media": [media_json(m) for m in found]}}})
        elif "SaveMediaListEntry" in query:
            media_id = variables["m"]
            e = entries.setdefault(media_id, {"id": next_entry[0], "status": "CURRENT", "progress": 0, "progressVolumes": 0, "score": 0})
            if e["id"] == next_entry[0]:
                next_entry[0] += 1
            for var, key in (("st", "status"), ("p", "progress"), ("pv", "progressVolumes")):
                if var in variables:
                    e[key] = variables[var]
            if "sc" in variables:
                e["score"] = variables["sc"]
            for var, key in (("sa", "startedAt"), ("ca", "completedAt")):
                if var in variables:
                    e[key] = variables[var]
            print(f"save media {media_id}: {json.dumps({k: variables[k] for k in variables if k != 'm'})}", flush=True)
            self._send(200, {"data": {"SaveMediaListEntry": entry_json(media_id)}})
        elif "DeleteMediaListEntry" in query:
            gone = [m for m, e in entries.items() if e["id"] == variables.get("id")]
            for m in gone:
                del entries[m]
            print(f"delete entry {variables.get('id')}", flush=True)
            self._send(200, {"data": {"DeleteMediaListEntry": {"deleted": bool(gone)}}})
        elif "Media(" in query:
            media = next((m for m in CATALOG if m["id"] == variables.get("m")), None)
            if media is None:
                self._send(404, {"errors": [{"message": "Not Found."}], "data": {"Media": None}})
            else:
                self._send(200, {"data": {"Media": media_json(media, with_entry=True)}})
        else:
            self._send(400, {"errors": [{"message": "unsupported query"}]})


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--port", type=int, default=5099)
    args = ap.parse_args()
    print(f"fake AniList on port {args.port}", flush=True)
    ThreadingHTTPServer(("0.0.0.0", args.port), Handler).serve_forever()
