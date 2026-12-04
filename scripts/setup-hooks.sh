#!/bin/bash
set -eu
export LC_ALL=C

ROOT="$(git rev-parse --show-toplevel)"
cd "$ROOT"

git config core.hooksPath .githooks
echo "Git hooks configured: core.hooksPath=.githooks"
