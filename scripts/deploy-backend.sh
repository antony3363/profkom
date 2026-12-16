#!/usr/bin/env bash
set -euo pipefail

# Install outside the deploy checkout and run from the deployment timer.
: "${PROFKOM_HEALTH_URL:?Set the verified local backend health URL}"
: "${PROFKOM_CHECKOUT:=$HOME/profkom}"

services=(eureka-server auth-service events-service check-in-service
          shop-service transactions-service profile-service gateway-service)
cd "$PROFKOM_CHECKOUT"
exec 9>"$HOME/.profkom-backend-deploy.lock"
flock -w 30 9

[[ $(git branch --show-current) == main ]]
[[ -z $(git status --porcelain --untracked-files=no) ]]
previous=$(git rev-parse HEAD)
git fetch --no-tags https://github.com/antony3363/profkom.git refs/heads/main
target=$(git rev-parse FETCH_HEAD)
[[ "$target" != "$previous" ]] || exit 0

api='https://api.github.com/repos/antony3363/profkom/actions/workflows/backend-ci.yml/runs'
runs=$(curl --fail --silent --show-error --max-time 15 --get \
  --data-urlencode 'branch=main' --data-urlencode 'event=push' \
  --data-urlencode "head_sha=$target" --data-urlencode 'per_page=20' "$api")
if ! jq -e --arg sha "$target" '.workflow_runs | any(
  .head_sha == $sha and .head_branch == "main" and .event == "push" and
  .status == "completed" and .conclusion == "success" and
  .head_repository.full_name == "antony3363/profkom"
)' <<<"$runs" >/dev/null; then
  echo "Waiting for successful Backend CI on $target."
  exit 0
fi
git merge-base --is-ancestor "$previous" "$target"

healthy() {
  local status
  status=$(curl --silent --show-error --max-time 5 --output /dev/null \
    --write-out '%{http_code}' "$PROFKOM_HEALTH_URL") && [[ "$status" == 2[0-9][0-9] ]]
}

healthy || { echo 'Current backend HTTP check failed.' >&2; exit 1; }

# Refuse changes that need a Compose or database migration review.
if ! git diff --quiet "$previous" "$target" -- docker-compose.yml docker; then
  echo 'Compose or database bootstrap changed. Review before deploying.' >&2
  exit 1
fi

rolled_out=false
rollback() {
  echo "Deployment failed. Restoring $previous." >&2
  git reset --keep "$previous" || return 1
  if [[ "$rolled_out" == true ]]; then
    docker compose build "${services[@]}" &&
      docker compose up -d --no-deps --wait --wait-timeout 90 "${services[@]}"
  fi
}

if git diff --quiet "$previous" "$target" --     auth_service check_in_service eureka_server events_service     gateway_service profile_service shop_service transactions_service; then
  git merge --ff-only "$target"
  exit 0
fi

failure_marker="$HOME/.profkom-backend-deploy-failed"
if [[ -f "$failure_marker" && $(<"$failure_marker") == "$target" ]]; then
  echo "Deployment of $target already failed. Review the log before retrying." >&2
  exit 1
fi

printf '%s\n' "$target" > "$failure_marker"
git merge --ff-only "$target"
if ! docker compose build "${services[@]}"; then
  rollback
  exit 1
fi
rolled_out=true
if docker compose up -d --no-deps --wait --wait-timeout 90 "${services[@]}"; then
  for ((attempt = 0; attempt < 18; attempt++)); do
    if healthy; then
      rm -f -- "$failure_marker"
      printf 'Deployed %s\n' "$target"
      exit 0
    fi
    sleep 5
  done
fi
rollback
exit 1
