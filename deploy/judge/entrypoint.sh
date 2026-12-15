#!/bin/sh
set -eu

set -- \
  --silent=true \
  --parallelism="${JUDGE_PARALLELISM:-2}" \
  --file-timeout=10m \
  "$@"

if [ -n "${JUDGE_AUTH_TOKEN:-}" ]; then
  set -- "$@" --auth-token "$JUDGE_AUTH_TOKEN"
fi

exec /judge/go-judge "$@"
