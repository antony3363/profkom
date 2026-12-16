#!/usr/bin/env bash
set -euo pipefail

# Install outside the deploy checkout and invoke as a forced SSH command.
if [[ ! ${SSH_ORIGINAL_COMMAND:-} =~ ^deploy-backend\ ([0-9a-f]{40})$ ]]; then
  echo 'Expected deploy-backend followed by a full Git SHA.' >&2
  exit 2
fi
target=${BASH_REMATCH[1]}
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
[[ $(git rev-parse FETCH_HEAD) == "$target" ]] || {
  echo 'Skipping superseded deployment.'
  exit 0
}
[[ "$target" != "$previous" ]] || exit 0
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

git merge --ff-only "$target"
if ! docker compose build "${services[@]}"; then
  rollback
  exit 1
fi
rolled_out=true
if docker compose up -d --no-deps --wait --wait-timeout 90 "${services[@]}"; then
  for ((attempt = 0; attempt < 18; attempt++)); do
    if healthy; then
      printf 'Deployed %s\n' "$target"
      exit 0
    fi
    sleep 5
  done
fi
rollback
exit 1
