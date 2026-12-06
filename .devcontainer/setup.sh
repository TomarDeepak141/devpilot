#!/usr/bin/env bash
set -euo pipefail

if [[ ! -f .env.production ]]; then
  cp .env.production.example .env.production
  jwt_secret="$(openssl rand -base64 32)"
  runner_token="$(openssl rand -hex 32)"
  sed -i "s|^JWT_SECRET=.*|JWT_SECRET=${jwt_secret}|" .env.production
  sed -i "s|^DEVPILOT_RUNNER_TOKEN=.*|DEVPILOT_RUNNER_TOKEN=${runner_token}|" .env.production
  chmod 600 .env.production
  echo "Created a private .env.production with generated local secrets."
else
  echo ".env.production already exists; leaving it unchanged."
fi
