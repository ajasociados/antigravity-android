#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PORT="${BRIDGE_PORT:-8765}"
CLOUDFLARED_BIN="${HOME}/.local/bin/cloudflared"
if command -v cloudflared >/dev/null 2>&1; then
  CLOUDFLARED_BIN="$(command -v cloudflared)"
fi

TAILSCALE_BIN=""
if command -v tailscale >/dev/null 2>&1; then
  TAILSCALE_BIN="$(command -v tailscale)"
elif [ -x "/Applications/Tailscale.app/Contents/MacOS/Tailscale" ]; then
  TAILSCALE_BIN="/Applications/Tailscale.app/Contents/MacOS/Tailscale"
fi

LOCAL_IP="$(ipconfig getifaddr en0 2>/dev/null || ipconfig getifaddr en1 2>/dev/null || echo '127.0.0.1')"
TAILSCALE_IP=""
if [ -n "${TAILSCALE_BIN}" ]; then
  TAILSCALE_IP="$("${TAILSCALE_BIN}" ip -4 2>/dev/null | head -n 1 || true)"
fi

EXISTING_PID="$(lsof -tiTCP:"${PORT}" -sTCP:LISTEN 2>/dev/null || true)"
if [ -n "${EXISTING_PID}" ]; then
  kill "${EXISTING_PID}" 2>/dev/null || true
  sleep 0.5
fi

BRIDGE_PID=""
TUNNEL_PID=""
cleanup() {
  [ -n "${TUNNEL_PID}" ] && kill "${TUNNEL_PID}" 2>/dev/null || true
  [ -n "${BRIDGE_PID}" ] && kill "${BRIDGE_PID}" 2>/dev/null || true
}
trap cleanup EXIT INT TERM

echo "=== AntigravityDJ Mac Bridge ==="
echo "Red local (Wi-Fi/Hotspot): http://${LOCAL_IP}:${PORT}"
if [ -n "${TAILSCALE_IP}" ]; then
  echo "Tailscale (Wi-Fi y 4.5G):  http://${TAILSCALE_IP}:${PORT}"
else
  echo "Tip: instala Tailscale para tener URL fija en Wi-Fi y 4.5G."
fi

python3 "${SCRIPT_DIR}/bridge_server.py" --port "${PORT}" &
BRIDGE_PID=$!
sleep 1

if [ "${USE_CLOUDFLARED:-0}" = "1" ] && [ -x "${CLOUDFLARED_BIN}" ]; then
  TUNNEL_LOG="/tmp/antigravity_tunnel.log"
  rm -f "${TUNNEL_LOG}"
  "${CLOUDFLARED_BIN}" tunnel --url "http://127.0.0.1:${PORT}" --no-autoupdate >"${TUNNEL_LOG}" 2>&1 &
  TUNNEL_PID=$!

  echo "Abriendo túnel HTTPS opcional..."
  TUNNEL_URL=""
  for _ in $(seq 1 25); do
    TUNNEL_URL="$(grep -Eo 'https://[a-zA-Z0-9.-]+\.trycloudflare\.com' "${TUNNEL_LOG}" 2>/dev/null | head -n 1 || true)"
    if [ -n "${TUNNEL_URL}" ]; then
      echo "Túnel HTTPS: ${TUNNEL_URL}"
      break
    fi
    sleep 1
  done
fi

wait "${BRIDGE_PID}"
