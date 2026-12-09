#!/usr/bin/env python3
"""
Puente HTTP seguro para conectar AntigravityDJ (Android) con las conversaciones
locales de Antigravity en esta Mac.
"""

import argparse
import json
import os
import secrets
import urllib.error
import urllib.parse
import urllib.request
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

BRAIN_DIR = Path.home() / ".gemini" / "antigravity" / "brain"
TOKEN_FILE = Path.home() / ".antigravity_bridge_token"
PROJECT_ROOTS = [
    Path.home() / "Documents",
    Path.home() / ".gemini" / "antigravity" / "scratch",
]


def list_user_projects() -> list:
    items = []
    for root in PROJECT_ROOTS:
        if not root.exists() or not root.is_dir():
            continue
        for child in sorted(root.iterdir(), key=lambda p: p.name.lower()):
            if child.name.startswith(".") or not child.is_dir():
                continue
            items.append({
                "name": child.name,
                "path": str(child),
                "isDir": True,
                "size": 0,
            })
    return items


def browse_path(raw_path: str) -> dict:
    target = Path(raw_path).expanduser().resolve()
    home = Path.home().resolve()
    if home not in target.parents and target != home:
        raise PermissionError("Solo se permiten rutas dentro de tu carpeta personal.")
    if not target.exists():
        raise FileNotFoundError("Ruta no encontrada.")

    if target.is_dir():
        entries = []
        for child in sorted(target.iterdir(), key=lambda p: (not p.is_dir(), p.name.lower())):
            if child.name.startswith(".") or child.name in ("build", "node_modules", ".gradle"):
                continue
            entries.append({
                "name": child.name,
                "path": str(child),
                "isDir": child.is_dir(),
                "size": child.stat().st_size if child.is_file() else 0,
            })
        return {"path": str(target), "isDir": True, "entries": entries[:150]}

    raw_bytes = target.read_bytes()[:120_000]
    content = raw_bytes.decode("utf-8", errors="replace")
    return {
        "path": str(target),
        "name": target.name,
        "isDir": False,
        "content": content,
    }


def load_or_create_token() -> str:
    env_token = os.environ.get("BRIDGE_TOKEN", "").strip()
    if env_token:
        return env_token
    if TOKEN_FILE.exists():
        saved = TOKEN_FILE.read_text(encoding="utf-8").strip()
        if saved:
            return saved
    token = secrets.token_urlsafe(24)
    TOKEN_FILE.write_text(token, encoding="utf-8")
    os.chmod(TOKEN_FILE, 0o600)
    return token


def call_conversation_service(method: str, payload: dict) -> dict:
    ls_addr = os.environ.get("ANTIGRAVITY_LS_ADDRESS", "").strip()
    csrf = os.environ.get("ANTIGRAVITY_CSRF_TOKEN", "").strip()
    if not ls_addr or not csrf:
        raise RuntimeError("LS_UNAVAILABLE")

    url = f"http://{ls_addr}/product.v1.ConversationService/{method}"
    data = json.dumps(payload).encode("utf-8")
    req = urllib.request.Request(
        url,
        data=data,
        method="POST",
        headers={
            "Content-Type": "application/json",
            "Connect-Protocol-Version": "1",
            "x-antigravity-csrf-token": csrf,
        },
    )
    with urllib.request.urlopen(req, timeout=15) as resp:
        return json.loads(resp.read().decode("utf-8"))


def read_transcript_messages(conv_id: str) -> list:
    transcript_path = BRAIN_DIR / conv_id / ".system_generated" / "logs" / "transcript.jsonl"
    if not transcript_path.exists():
        return []

    messages = []
    with transcript_path.open("r", encoding="utf-8") as f:
        for line in f:
            line = line.strip()
            if not line:
                continue
            try:
                obj = json.loads(line)
            except json.JSONDecodeError:
                continue

            msg_type = obj.get("type")
            content = (obj.get("content") or "").strip()
            if not content:
                continue

            if msg_type == "USER_INPUT":
                messages.append({
                    "id": f"u_{obj.get('step_index', len(messages))}",
                    "role": "USER",
                    "text": content,
                    "createdAt": obj.get("created_at", ""),
                })
            elif msg_type == "PLANNER_RESPONSE":
                messages.append({
                    "id": f"m_{obj.get('step_index', len(messages))}",
                    "role": "MODEL",
                    "text": content,
                    "createdAt": obj.get("created_at", ""),
                })
    return messages


def list_local_conversations(limit: int = 30) -> list:
    try:
        res = call_conversation_service(
            "ListConversations",
            {"pageSize": limit, "includeArchived": False},
        )
        items = []
        for conv in res.get("conversations", []):
            annotations = conv.get("annotations") or {}
            state = conv.get("state") or {}
            title = (annotations.get("title") or state.get("summary") or "Conversación").strip()
            items.append({
                "id": conv.get("id", ""),
                "title": title,
                "runState": state.get("runState", "RUN_STATE_IDLE"),
                "updateTime": state.get("updateTime", ""),
            })
        return items
    except Exception:
        # Fallback leyendo los transcripts en disco si el LS no está en env
        if not BRAIN_DIR.exists():
            return []
        convs = []
        for entry in BRAIN_DIR.iterdir():
            if not entry.is_dir():
                continue
            transcript = entry / ".system_generated" / "logs" / "transcript.jsonl"
            if not transcript.exists():
                continue
            msgs = read_transcript_messages(entry.name)
            first_user = next((m["text"] for m in msgs if m["role"] == "USER"), entry.name)
            title = first_user.replace("\n", " ").strip()
            if len(title) > 48:
                title = title[:48] + "…"
            convs.append({
                "id": entry.name,
                "title": title or entry.name,
                "runState": "RUN_STATE_IDLE",
                "mtime": transcript.stat().st_mtime,
            })
        convs.sort(key=lambda x: x["mtime"], reverse=True)
        for c in convs:
            c.pop("mtime", None)
        return convs[:limit]


class BridgeHandler(BaseHTTPRequestHandler):
    auth_token = ""

    def log_message(self, format, *args):
        return

    def _send_json(self, code: int, payload: dict):
        body = json.dumps(payload, ensure_ascii=False).encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def _is_authorized(self) -> bool:
        auth = self.headers.get("Authorization", "")
        return auth == f"Bearer {self.auth_token}"

    def do_GET(self):
        if not self._is_authorized():
            self._send_json(401, {"error": "Token inválido o faltante."})
            return

        parsed = urllib.parse.urlparse(self.path)
        path = parsed.path
        if path == "/health":
            ls_ready = bool(
                os.environ.get("ANTIGRAVITY_LS_ADDRESS")
                and os.environ.get("ANTIGRAVITY_CSRF_TOKEN")
            )
            self._send_json(200, {"ok": True, "lsConnected": ls_ready})
            return

        if path == "/projects":
            self._send_json(200, {"entries": list_user_projects()})
            return

        if path == "/files":
            qs = urllib.parse.parse_qs(parsed.query)
            target_path = (qs.get("path") or [""])[0]
            if not target_path:
                self._send_json(400, {"error": "Falta el parámetro path."})
                return
            try:
                self._send_json(200, browse_path(target_path))
            except PermissionError as e:
                self._send_json(403, {"error": str(e)})
            except FileNotFoundError as e:
                self._send_json(404, {"error": str(e)})
            except Exception as e:
                self._send_json(500, {"error": str(e)})
            return

        if path == "/conversations":
            self._send_json(200, {"conversations": list_local_conversations()})
            return

        if path.startswith("/conversations/"):
            conv_id = path.removeprefix("/conversations/").strip("/")
            if not conv_id or "/" in conv_id or ".." in conv_id:
                self._send_json(400, {"error": "ID inválido."})
                return

            run_state = "RUN_STATE_IDLE"
            title = conv_id
            try:
                info = call_conversation_service("GetConversation", {"conversationId": conv_id})
                conv = info.get("conversation") or info
                annotations = conv.get("annotations") or {}
                state = conv.get("state") or {}
                title = (annotations.get("title") or state.get("summary") or conv_id).strip()
                run_state = state.get("runState", "RUN_STATE_IDLE")
            except Exception:
                pass

            messages = read_transcript_messages(conv_id)
            self._send_json(
                200,
                {
                    "id": conv_id,
                    "title": title,
                    "runState": run_state,
                    "messages": messages,
                },
            )
            return

        self._send_json(404, {"error": "Ruta no encontrada."})

    def do_POST(self):
        if not self._is_authorized():
            self._send_json(401, {"error": "Token inválido o faltante."})
            return

        path = self.path.split("?", 1)[0]
        if path != "/conversations":
            self._send_json(404, {"error": "Ruta no encontrada."})
            return

        length = int(self.headers.get("Content-Length", "0") or 0)
        raw = self.rfile.read(length) if length > 0 else b"{}"
        try:
            body = json.loads(raw.decode("utf-8"))
        except json.JSONDecodeError:
            self._send_json(400, {"error": "JSON inválido."})
            return

        prompt = (body.get("prompt") or "").strip()
        title = (body.get("title") or "").strip()
        if not prompt:
            self._send_json(400, {"error": "El prompt no puede estar vacío."})
            return

        payload = {
            "model": "flash",
            "prompt": [{"text": prompt}],
        }
        if title:
            payload["title"] = title

        try:
            res = call_conversation_service("CreateConversation", payload)
            conv = res.get("conversation") or res
            conv_id = conv.get("id", "")
            self._send_json(
                200,
                {
                    "id": conv_id,
                    "title": title or prompt[:40],
                    "runState": (conv.get("state") or {}).get("runState", "RUN_STATE_RUNNING"),
                },
            )
        except RuntimeError as e:
            if str(e) == "LS_UNAVAILABLE":
                self._send_json(
                    503,
                    {
                        "error": (
                            "El puente no tiene acceso a ANTIGRAVITY_LS_ADDRESS. "
                            "Puedes leer conversaciones guardadas, o iniciar el puente desde Antigravity para crear nuevas."
                        )
                    },
                )
            else:
                self._send_json(500, {"error": str(e)})
        except urllib.error.HTTPError as e:
            self._send_json(502, {"error": f"Error del servidor Antigravity: HTTP {e.code}"})
        except Exception as e:
            self._send_json(500, {"error": str(e)})


def main():
    parser = argparse.ArgumentParser(description="Puente Mac para AntigravityDJ")
    parser.add_argument("--host", default="0.0.0.0")
    parser.add_argument("--port", type=int, default=int(os.environ.get("BRIDGE_PORT", "8765")))
    args = parser.parse_args()

    token = load_or_create_token()
    BridgeHandler.auth_token = token

    server = ThreadingHTTPServer((args.host, args.port), BridgeHandler)
    print(f"AntigravityDJ Mac Bridge escuchando en http://{args.host}:{args.port}")
    print(f"Token de acceso: {token}")
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        print("\nPuente detenido.")
        server.server_close()


if __name__ == "__main__":
    main()
