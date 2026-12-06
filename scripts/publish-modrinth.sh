#!/usr/bin/env bash
#
# Publishes Splitscreen LAN (and the HakuLib dependency) to Modrinth.
#
# Usage:
#   MODRINTH_TOKEN=mrp_xxx scripts/publish-modrinth.sh
#   MODRINTH_TOKEN=mrp_xxx scripts/publish-modrinth.sh --version-type beta
#
# Optional environment variables:
#   MODRINTH_PROJECT_ID          - reuse an existing "splitscreen-lan" project
#   MODRINTH_HAKULIB_PROJECT_ID  - reuse an existing "hakulib" project
#   MODRINTH_VERSION             - override the version number (default: gradle.properties)
#
# Requirements: bash, curl, jq  (no python, no Node, no Gradle plugin needed)
#
set -euo pipefail

API="https://api.modrinth.com/v2"
UA="Charoghchi/splitscreen-lan/0.1.0 (https://github.com/Charoghchi/splitscreen-lan)"
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

: "${MODRINTH_TOKEN:?Set MODRINTH_TOKEN to a Modrinth API token (Settings -> PATs, scopes: PROJECT_CREATE, PROJECT_WRITE, VERSION_CREATE)}"

MOD_VERSION="$(sed -n 's/^mod_version=//p' "${ROOT}/gradle.properties")"
HAKULIB_VERSION="$(sed -n 's/^hakulib_version=//p' "${ROOT}/gradle.properties")"
MC_VERSION="$(sed -n 's/^minecraft_version=//p' "${ROOT}/gradle.properties")"

VERSION_TYPE="alpha"
[[ "${MOD_VERSION}" == *"alpha"* ]] || VERSION_TYPE="release"
[[ "${MOD_VERSION}" == *"beta"* ]] && VERSION_TYPE="beta"

while [[ $# -gt 0 ]]; do
  case "$1" in
    --version) MOD_VERSION="$2"; shift 2 ;;
    --version-type) VERSION_TYPE="$2"; shift 2 ;;
    --jar) JAR_MAIN="$2"; shift 2 ;;
    --hakulib-jar) JAR_LIB="$2"; shift 2 ;;
    --skip-hakulib) SKIP_HAKULIB=1; shift ;;
    -h|--help) sed -n '2,20p' "$0"; exit 0 ;;
    *) echo "Unknown option: $1" >&2; exit 1 ;;
  esac
done

pick_jar() {
  local dir="$1" pattern="$2"
  local found
  found="$(find "$dir" -maxdepth 1 -name "${pattern}" ! -name '*-sources.jar' ! -name '*-dev.jar' | head -n 1)"
  echo "$found"
}

JAR_MAIN="${JAR_MAIN:-$(pick_jar "${ROOT}/build/libs" "splitscreen-lan-*.jar")}"
JAR_LIB="${JAR_LIB:-$(pick_jar "${ROOT}/hakulib/build/libs" "hakulib-*.jar")}"
BODY_FILE="${ROOT}/modrinth/description.md"
CHANGELOG_FILE="${ROOT}/modrinth/CHANGELOG.md"
ICON_FILE="${ROOT}/modrinth/icon.png"

say() { printf '\033[1;36m==>\033[0m %s\n' "$*"; }

[[ -f "${JAR_MAIN}" ]] || { echo "Missing main jar (run ./gradlew build first)" >&2; exit 1; }
if [[ -z "${SKIP_HAKULIB:-}" && ! -f "${JAR_LIB}" ]]; then
  echo "Missing hakulib jar (run ./gradlew build first)" >&2
  exit 1
fi

# GET a project by slug/id. Prints the project id, or nothing when it does not exist.
project_id() {
  local ref="$1" code
  code="$(curl -sS -o /tmp/mr_proj.json -w '%{http_code}' -H "User-Agent: ${UA}" "${API}/project/${ref}" || true)"
  if [[ "${code}" == "200" ]]; then jq -r '.id' /tmp/mr_proj.json; fi
}

# ensure_project <slug> <create-json>
# Creates the project when missing, then always refreshes the page body/description.
ensure_project() {
  local slug="$1" payload="$2" id
  id="${MODRINTH_PROJECT_ID:-}"
  if [[ "${slug}" == "hakulib" ]]; then id="${MODRINTH_HAKULIB_PROJECT_ID:-${id}}"; fi
  [[ -n "${id}" ]] || id="$(project_id "${slug}")"

  if [[ -z "${id}" ]]; then
    say "Creating Modrinth project '${slug}'"
    curl -sS -X POST "${API}/project" \
      -H "Authorization: Bearer ${MODRINTH_TOKEN}" \
      -H "User-Agent: ${UA}" \
      -H "Content-Type: application/json" \
      --data-binary "${payload}" > /tmp/mr_created.json
    id="$(jq -r '.id // empty' /tmp/mr_created.json)"
    [[ -n "${id}" ]] || { echo "Project creation failed:" >&2; cat /tmp/mr_created.json >&2; exit 1; }
  else
    say "Updating Modrinth project '${slug}' (${id})"
    jq '{body, description, categories, source_url, issues_url}' <<< "${payload}" \
      | curl -sS -X PATCH "${API}/project/${id}" \
          -H "Authorization: Bearer ${MODRINTH_TOKEN}" \
          -H "User-Agent: ${UA}" \
          -H "Content-Type: application/json" \
          --data-binary @- > /dev/null
  fi

  if [[ -f "${ICON_FILE}" ]]; then
    say "Uploading project icon"
    curl -sS -X PATCH "${API}/project/${id}/icon" \
      -H "Authorization: Bearer ${MODRINTH_TOKEN}" \
      -H "User-Agent: ${UA}" \
      -F "icon=@${ICON_FILE}" > /dev/null || true
  fi
  echo "${id}"
}

# dep <slug> <dependency_type>  -> JSON object, or nothing when the slug is not on Modrinth
dep() {
  local id
  id="$(project_id "$1" || true)"
  if [[ -n "${id}" ]]; then
    jq -nc --arg id "${id}" --arg t "$2" '{project_id:$id, dependency_type:$t}'
  fi
}

# upload_version <project_id> <name> <version_number> <jar> <version_type> <dependencies-json>
upload_version() {
  local pid="$1" name="$2" ver="$3" jar="$4" vtype="$5" deps="$6" data code
  data="$(jq -nc \
    --arg pid "${pid}" \
    --arg name "${name}" \
    --arg ver "${ver}" \
    --arg changelog "$(cat "${CHANGELOG_FILE}")" \
    --arg mc "${MC_VERSION}" \
    --arg vtype "${vtype}" \
    --argjson deps "${deps}" \
    '{project_id:$pid, name:$name, version_number:$ver, changelog:$changelog,
      dependencies:$deps, game_versions:[$mc], version_type:$vtype, loaders:["fabric"],
      featured:true, file_parts:["file"], primary_file:"file"}')"

  say "Uploading ${name} ${ver} ($(basename "${jar}"))"
  code="$(curl -sS -o /tmp/mr_ver.json -w '%{http_code}' -X POST "${API}/version" \
    -H "Authorization: Bearer ${MODRINTH_TOKEN}" \
    -H "User-Agent: ${UA}" \
    -F "data=${data};type=application/json" \
    -F "file=@${jar};type=application/java-archive")"

  if [[ "${code}" == "200" ]]; then
    say "Published: https://modrinth.com/mod/${pid}/version/$(jq -r '.version_number' /tmp/mr_ver.json)"
  else
    echo "Version upload returned HTTP ${code}:" >&2
    cat /tmp/mr_ver.json >&2
    exit 1
  fi
}

BODY="$(cat "${BODY_FILE}")"

# ---------------------------------------------------------------- HakuLib (library)
LIB_ID=""
if [[ -z "${SKIP_HAKULIB:-}" && -f "${JAR_LIB}" ]]; then
  LIB_PAYLOAD="$(jq -nc \
    --arg slug "hakulib" \
    --arg body "$(cat "${ROOT}/modrinth/hakulib-description.md" 2>/dev/null || echo 'Shared Fabric 26.3 library used by Splitscreen LAN.')" \
    '{slug:$slug, title:"HakuLib", description:"Shared Fabric 26.3 library mod: universal SDL3 controller support, borderless window layout and config utilities.",
      body:$body, categories:["library","client-side"], additional_categories:[],
      client_side:"required", server_side:"unsupported", license_id:"MIT",
      source_url:"https://github.com/Charoghchi/splitscreen-lan", issues_url:"https://github.com/Charoghchi/splitscreen-lan/issues"}')"
  LIB_ID="$(ensure_project "hakulib" "${LIB_PAYLOAD}")"
fi

# ---------------------------------------------------------------- Splitscreen LAN
DEPS="$(
  {
    dep "fabric-api" "required"
    dep "ferrite-core" "required"
    [[ -n "${LIB_ID}" ]] && jq -nc --arg id "${LIB_ID}" '{project_id:$id, dependency_type:"required"}'
    dep "modmenu" "optional"
    dep "controlify" "optional"
  } | jq -sc '.'
)"

MAIN_PAYLOAD="$(jq -nc \
  --arg body "${BODY}" \
  '{slug:"splitscreen-lan", title:"Splitscreen LAN",
    description:"a simple mod that adds splitscreen to minecraft",
    body:$body, categories:["game-mechanics","utility","social","client-side"], additional_categories:[],
    client_side:"required", server_side:"unsupported", license_id:"MIT",
    source_url:"https://github.com/Charoghchi/splitscreen-lan", issues_url:"https://github.com/Charoghchi/splitscreen-lan/issues"}')"

MAIN_ID="$(ensure_project "splitscreen-lan" "${MAIN_PAYLOAD}")"

if [[ -n "${LIB_ID}" ]]; then
  upload_version "${LIB_ID}" "HakuLib" "${HAKULIB_VERSION}" "${JAR_LIB}" "release" "$(dep "fabric-api" "required" | jq -sc '.')"
fi

upload_version "${MAIN_ID}" "Splitscreen LAN" "${MOD_VERSION}" "${JAR_MAIN}" "${VERSION_TYPE}" "${DEPS}"

say "Done. https://modrinth.com/mod/splitscreen-lan"
