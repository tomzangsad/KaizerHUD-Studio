#!/usr/bin/env bash
#
# KaizerHUD Studio - Upstream Sync / macOS Universal Build / GitHub Release
#
# Usage:
#   ./update-release-macos.sh sync
#   ./update-release-macos.sh release 1.1.5
#
# "sync"    : Sync upstream/main -> your main -> feature/macos-support,
#             test/build Universal DMG, push feature branch, open/update PR.
# "release" : Run AFTER the PR has been merged into your own main.
#             Set the macOS overlay + Cargo package version, test/build,
#             push main, create/push tag, and publish GitHub Release + DMG.
#
# Safety:
# - Never force-push.
# - Never reset/clean user files.
# - Stops if the working tree is dirty or a merge conflicts.
# - Does not modify src-tauri/tauri.conf.json.
#

set -Eeuo pipefail

OWNER="LeKZanGx"
REPO="KaizerHUD-Studio"
UPSTREAM_OWNER="tomzangsad"
UPSTREAM_REPO="KaizerHUD-Studio"
MAIN_BRANCH="main"
MACOS_BRANCH="feature/macos-support"
TARGET="universal-apple-darwin"
REMOTE_URL="https://github.com/${OWNER}/${REPO}.git"
UPSTREAM_URL="https://github.com/${UPSTREAM_OWNER}/${UPSTREAM_REPO}.git"

log()  { printf "\n\033[1;36m[KaizerHUD]\033[0m %s\n" "$*"; }
warn() { printf "\n\033[1;33m[WARNING]\033[0m %s\n" "$*" >&2; }
die()  { printf "\n\033[1;31m[ERROR]\033[0m %s\n" "$*" >&2; exit 1; }

usage() {
  cat <<'USAGE'
KaizerHUD Studio updater

  Sync upstream and prepare macOS PR:
    ./update-release-macos.sh sync

  Publish a release after the macOS PR has been merged into main:
    ./update-release-macos.sh release 1.1.5

The release version must be a new semantic version (for example 1.1.5).
This script does not modify src-tauri/tauri.conf.json.
USAGE
}

require_clean_tree() {
  if [[ -n "$(git status --porcelain)" ]]; then
    git status --short
    die "Working tree is not clean. Commit or stash your work before continuing. Nothing was reset or deleted."
  fi
}

require_tools() {
  command -v git >/dev/null 2>&1 || die "Git is not installed."
  command -v cargo >/dev/null 2>&1 || die "Rust/Cargo is not installed."
  command -v python3 >/dev/null 2>&1 || die "python3 is required."
  command -v gh >/dev/null 2>&1 || die "GitHub CLI is missing. Install with: brew install gh"
  gh auth status >/dev/null 2>&1 || die "GitHub CLI is not authenticated. Run: gh auth login"
}

check_repo_and_remotes() {
  git rev-parse --show-toplevel >/dev/null 2>&1 || die "Run this script from inside the KaizerHUD-Studio repository."
  ROOT="$(git rev-parse --show-toplevel)"
  cd "$ROOT"

  local origin_url upstream_url
  origin_url="$(git remote get-url origin 2>/dev/null || true)"
  upstream_url="$(git remote get-url upstream 2>/dev/null || true)"

  if [[ -z "$origin_url" ]]; then
    git remote add origin "$REMOTE_URL"
  else
    git remote set-url origin "$REMOTE_URL"
  fi

  if [[ -z "$upstream_url" ]]; then
    git remote add upstream "$UPSTREAM_URL"
  else
    git remote set-url upstream "$UPSTREAM_URL"
  fi

  log "Configured remotes:"
  git remote -v
}

check_macos_files() {
  [[ -f "src-tauri/tauri.conf.json" ]] || die "Missing src-tauri/tauri.conf.json"
  [[ -f "src-tauri/tauri.macos.conf.json" ]] || die "Missing src-tauri/tauri.macos.conf.json. Create it before running this script."
  [[ -f "src-tauri/Cargo.toml" ]] || die "Missing src-tauri/Cargo.toml"
}
