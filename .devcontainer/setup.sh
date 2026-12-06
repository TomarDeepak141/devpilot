#!/usr/bin/env bash
set -euo pipefail

echo "Preparing the DevPilot frontend..."
cd "$(dirname "$0")/.."
npm --prefix frontend ci
echo
echo "Setup complete. Start DevPilot with: bash scripts/start-dev.sh"
