#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")/../frontend"
echo "Starting the DevPilot frontend on port 3000..."
npm run dev -- --hostname 0.0.0.0
