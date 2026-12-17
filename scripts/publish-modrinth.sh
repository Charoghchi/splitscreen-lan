#!/usr/bin/env bash
#
# Publishes Splitscreen LAN (and the HakuLib dependency) to Modrinth.
#
# Usage:
#   MODRINTH_TOKEN=mrp_xxx scripts/publish-modrinth.sh
#   MODRINTH_TOKEN=mrp_xxx scripts/publish-modrinth.sh --version-type beta
#   MODRINTH_TOKEN=mrp_xxx scripts/publish-modrinth.sh --check      # dry run: token + metadata only
#
# Optional environment variables:
#   MODRINTH_PROJECT_ID          - reuse an existing "splitscreen-lan" project
#   MODRINTH_HAKULIB_PROJECT_ID  - reuse an existing "hakulib" project
#
# Requirements: bash, curl, jq
#
set -uo pipefail

API="${MODRINTH_API:-https://api.modrinth.com/v2}"
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

MOD_VERSION="$(sed -n 's/^mod_version=//p' "${ROOT}/gradle.properties")"
HAKULIB_VERSION="$(sed -n 's/^hakulib_version=//p' "${ROOT}/gradle.properties")"
UA="Charoghchi/splitscreen-lan/${MOD_VERSION:-0.0.0} (https://github.com/Charoghchi/splitscreen-lan)"
MC_VERSION="$(sed -n 's/^minecraft_version=//p' "${ROOT}/gradle.properties")"
# Since 0.3.0a one jar covers everything between MC_MIN and MC_MAX, so the upload is
# listed for every game version in that range instead of a single one.
UNIFIED_JAR="${UNIFIED_JAR:-1}"

# Version scheme: 0.1.0a / 0.1.0a.1 (alpha), 0.2.0b (beta), anything else = release.
detect_version_type() {
  case "$1" in
    *alpha*) echo alpha ;;
    *beta*) echo beta ;;
    *[0-9]a|*[0-9]a.[0-9]*|*-alpha*) echo alpha ;;
    *[0-9]b|*[0-9]b.[0-9]*) echo beta ;;
    *) echo release ;;
  esac
}
VERSION_TYPE="$(detect_version_type "${MOD_VERSION}")"

PROP_MAIN_SLUG="$(sed -n 's/^modrinth_slug=//p' "${ROOT}/gradle.properties" 2>/dev/null)"
MAIN_SLUG="${MODRINTH_SLUG:-${PROP_MAIN_SLUG:-splitscreen}}"
PROP_MAIN_ID="$(sed -n 's/^modrinth_project_id=//p' "${ROOT}/gradle.properties" 2>/dev/null)"
PROP_LIB_ID="$(sed -n 's/^modrinth_hakulib_project_id=//p' "${ROOT}/gradle.properties" 2>/dev/null)"
PROP_LIB_SLUG="$(sed -n 's/^modrinth_hakulib_slug=//p' "${ROOT}/gradle.properties" 2>/dev/null)"
LIB_SLUG="${MODRINTH_HAKULIB_SLUG:-${PROP_LIB_SLUG:-hakulib}}"
CHECK_ONLY=0
SKIP_EXISTING=0
FROM_DIR=""
VER_OVERRIDE=""
LIB_VER_OVERRIDE=""

while [[ $# -gt 0 ]]; do
  case "$1" in
    --version) MOD_VERSION="$2"; shift 2 ;;
    --version-type) VERSION_TYPE="$2"; shift 2 ;;
    --game-version) MC_VERSION="$2"; shift 2 ;;
    --slug) MAIN_SLUG="$2"; shift 2 ;;
    --jar) JAR_MAIN="$2"; shift 2 ;;
    --hakulib-jar) JAR_LIB="$2"; shift 2 ;;
    --skip-hakulib) SKIP_HAKULIB=1; shift ;;
    --from-dir) FROM_DIR="$2"; shift 2 ;;
    --version-number) VER_OVERRIDE="$2"; shift 2 ;;
    --lib-version-number) LIB_VER_OVERRIDE="$2"; shift 2 ;;
    --check) CHECK_ONLY=1; shift ;;
    --skip-existing) SKIP_EXISTING=1; shift ;;
    -h|--help) sed -n '2,18p' "$0"; exit 0 ;;
    *) echo "Unknown option: $1" >&2; exit 1 ;;
  esac
done

say()  { printf '\033[1;36m==>\033[0m %s\n' "$*"; }
notice() {
  if [[ -n "${GITHUB_ACTIONS:-}" ]]; then printf '::notice::%s\n' "$(printf '%s' "$*" | tr '\n' ' ')"; fi
  printf '\033[1;35m[i]\033[0m %s\n' "$*"
}

warn() {
  if [[ -n "${GITHUB_ACTIONS:-}" ]]; then printf '::warning::%s\n' "$(printf '%s' "$*" | tr '\n' ' ')"; fi
  printf '\033[1;33m[!]\033[0m %s\n' "$*" >&2
}
die()  { printf '\033[1;31m[x]\033[0m %s\n' "$*" >&2; exit 1; }

# ---------------------------------------------------------------- token check
: "${MODRINTH_TOKEN:?Set MODRINTH_TOKEN to a Modrinth API token}"

# Most 401s are caused by a pasted token that carries spaces, quotes or a newline.
CLEAN_TOKEN="$(printf '%s' "${MODRINTH_TOKEN}" | tr -d '\r\n' | sed -e 's/^[[:space:]"'"'"']*//' -e 's/[[:space:]"'"'"']*$//')"
if [[ "${CLEAN_TOKEN}" != "${MODRINTH_TOKEN}" ]]; then
  warn "Removed quotes/whitespace from the token (length ${#MODRINTH_TOKEN} -> ${#CLEAN_TOKEN})."
  MODRINTH_TOKEN="${CLEAN_TOKEN}"
fi
say "Token: ${#MODRINTH_TOKEN} chars, starts with '${MODRINTH_TOKEN:0:4}'"
[[ "${MODRINTH_TOKEN}" == mrp_* ]] || warn "Modrinth personal access tokens start with 'mrp_' - is this the right value?"

say "Checking connection"
HTTP="$(curl -sS -o /tmp/mr_user.json -w '%{http_code}' \
  -H "Authorization: Bearer ${MODRINTH_TOKEN}" -H "User-Agent: ${UA}" "${API}/user" || echo 000)"
case "${HTTP}" in
  200)
    ACCOUNT="$(jq -r '.username // "unknown"' /tmp/mr_user.json)"
    say "Publishing as: ${ACCOUNT}  (https://modrinth.com/user/${ACCOUNT})"
    ;;
  401)
    warn "The token cannot read the account (it probably lacks the USER_READ scope) - that is fine as long as it has PROJECT_CREATE, PROJECT_WRITE, VERSION_CREATE and VERSION_WRITE. Continuing."
    ;;
  000)
    die "Cannot reach api.modrinth.com - check your internet connection / proxy."
    ;;
  *)
    warn "Account check returned HTTP ${HTTP}: $(head -c 200 /tmp/mr_user.json)"
    ;;
esac

# ---------------------------------------------------------------- game version
TAGS="$(curl -sS -H "User-Agent: ${UA}" "${API}/tag/game_version" || echo '[]')"
if [[ "${UNIFIED_JAR}" == "1" ]]; then
  say "Unified jar mode: the upload will be listed for every 26.1 - 26.3 game version."
elif jq -e --arg v "${MC_VERSION}" 'any(.[]; .version == $v)' <<< "${TAGS}" >/dev/null 2>&1; then
  say "Game version ${MC_VERSION} is available on Modrinth"
else
  FALLBACK="$(jq -r '[.[] | select(.version | startswith("26.")) | .version] | .[0] // empty' <<< "${TAGS}" 2>/dev/null)"
  if [[ -n "${FALLBACK}" && "${CHECK_ONLY}" == "0" ]]; then
    warn "Modrinth does not list Minecraft ${MC_VERSION} yet - publishing for ${FALLBACK} instead."
    warn "Override with: --game-version <version>"
    MC_VERSION="${FALLBACK}"
  else
    warn "Minecraft ${MC_VERSION} is not listed on Modrinth. Latest 26.x there: ${FALLBACK:-none}"
    [[ "${CHECK_ONLY}" == "1" ]] || die "Aborting before upload. Use --game-version to pick another."
  fi
fi

# A jar built for 26.1.2 also runs on every 26.1.x patch, so list all of them.
expand_game_versions() { # <minecraft version> -> JSON array of Modrinth tags
  local mc="$1" base out
  if [[ "${mc}" =~ ^([0-9]+\.[0-9]+)\.[0-9]+$ ]]; then
    base="${BASH_REMATCH[1]}"
    out="$(jq -c --arg b "${base}" \
      '[ .[] | select(.version == $b or (.version | startswith($b + "."))) | .version ]' \
      <<< "${TAGS}" 2>/dev/null)"
    if [[ -n "${out}" && "${out}" != "[]" ]]; then printf '%s' "${out}"; return 0; fi
  fi
  printf '["%s"]' "${mc}"
}

# Every game version covered by the unified 26.1 - 26.3 jar.
unified_game_versions() {
  local out
  out="$(jq -c '[ .[]
      | select(.version == "26.1" or (.version | startswith("26.1."))
            or .version == "26.2" or (.version | startswith("26.2."))
            or .version == "26.3" or (.version | startswith("26.3.")))
      | .version ]' <<< "${TAGS}" 2>/dev/null)"
  if [[ -n "${out}" && "${out}" != "[]" ]]; then printf '%s' "${out}"; else printf '["26.1","26.2","26.3"]'; fi
}

# ---------------------------------------------------------------- categories
WANTED_MAIN='["game-mechanics","utility","social","client-side"]'
WANTED_LIB='["library","client-side"]'
VALID_CATS="$(curl -sS -H "User-Agent: ${UA}" "${API}/tag/category" 2>/dev/null | jq -c '[.[] | select(.project_type=="mod") | .name]' 2>/dev/null)"
if [[ -n "${VALID_CATS}" && "${VALID_CATS}" != "null" ]]; then
  CATS_MAIN="$(jq -c --argjson want "${WANTED_MAIN}" --argjson valid "${VALID_CATS}" \
    '[ $want[] as $c | select($valid | index($c)) | $c ]')"
  CATS_LIB="$(jq -c --argjson want "${WANTED_LIB}" --argjson valid "${VALID_CATS}" \
    '[ $want[] as $c | select($valid | index($c)) | $c ]')"
  [[ "$(jq 'length' <<< "${CATS_MAIN}")" -gt 0 ]] || CATS_MAIN='["utility"]'
  [[ "$(jq 'length' <<< "${CATS_LIB}")" -gt 0 ]] || CATS_LIB='["library"]'
else
  CATS_MAIN="${WANTED_MAIN}"
  CATS_LIB="${WANTED_LIB}"
fi
say "Categories: $(jq -r 'join(", ")' <<< "${CATS_MAIN}")"

# ---------------------------------------------------------------- jars
pick_jar() {
  find "$1" -maxdepth 1 -name "$2" ! -name '*-sources.jar' ! -name '*-dev.jar' 2>/dev/null | head -n 1
}

JAR_MAIN="${JAR_MAIN:-$(pick_jar "${ROOT}/build/libs" "splitscreen-lan-*.jar")}"
JAR_LIB="${JAR_LIB:-$(pick_jar "${ROOT}/hakulib/build/libs" "hakulib-*.jar")}"

# One upload per Minecraft version. Either a single pair (default) or every
# "<name>-<version>+mc<minecraft>.jar" pair found in --from-dir, which is what
# the build matrix produces for 26.3 / 26.2 / 26.1.x.
PAIR_MC=(); PAIR_MAIN=(); PAIR_LIB=()
if [[ -n "${FROM_DIR}" ]]; then
  [[ -d "${FROM_DIR}" ]] || die "Directory not found: ${FROM_DIR}"
  while read -r mc; do
    [[ -n "${mc}" ]] || continue
    PAIR_MC+=("${mc}")
    PAIR_MAIN+=("$(pick_jar "${FROM_DIR}" "splitscreen-lan-*+mc${mc}.jar")")
    PAIR_LIB+=("$(pick_jar "${FROM_DIR}" "hakulib-*+mc${mc}.jar")")
  done < <(find "${FROM_DIR}" -maxdepth 1 -name 'splitscreen-lan-*.jar' -printf '%f\n' 2>/dev/null \
             | sed -n 's/.*+mc\(.*\)\.jar$/\1/p' | sort -V)
  [[ ${#PAIR_MC[@]} -gt 0 ]] \
    || die "No '<name>-<version>+mc<minecraft>.jar' files in ${FROM_DIR}. Build with './gradlew build' or point --from-dir at the downloaded artifacts."
  MULTI=1
  say "Publishing ${#PAIR_MC[@]} Minecraft version(s) from ${FROM_DIR}: ${PAIR_MC[*]}"
else
  PAIR_MC=("${MC_VERSION}")
  PAIR_MAIN=("${JAR_MAIN}")
  PAIR_LIB=("${JAR_LIB}")
fi

if [[ "${CHECK_ONLY}" == "1" ]]; then
  for i in "${!PAIR_MC[@]}"; do
    say "Check: MC ${PAIR_MC[$i]} -> main ${PAIR_MAIN[$i]:-<missing>} | lib ${PAIR_LIB[$i]:-<missing>}"
  done
  say "Check complete - no upload performed."
  exit 0
fi

for i in "${!PAIR_MC[@]}"; do
  [[ -n "${PAIR_MAIN[$i]:-}" && -f "${PAIR_MAIN[$i]}" ]] \
    || die "Main jar for Minecraft ${PAIR_MC[$i]} not found (${PAIR_MAIN[$i]:-none}). Run './gradlew build' first."
  if [[ "${SKIP_HAKULIB:-0}" == "0" ]] && [[ ! -f "${PAIR_LIB[$i]:-}" ]]; then
    warn "No HakuLib jar for Minecraft ${PAIR_MC[$i]} - that build is published without the library."
    PAIR_LIB[$i]=""
  fi
done

BODY_FILE="${ROOT}/modrinth/description.md"
CHANGELOG_FILE="${ROOT}/modrinth/CHANGELOG.md"
ICON_MAIN="${ROOT}/modrinth/icon.png"
ICON_LIB="${ROOT}/modrinth/hakulib-icon.png"

ENSURED_ID=""
CREATED_NOW=0

# ---------------------------------------------------------------- helpers
project_id() {
  local ref="$1" code
  code="$(curl -sS -o /tmp/mr_proj.json -w '%{http_code}' -H "User-Agent: ${UA}" \
    -H "Authorization: Bearer ${MODRINTH_TOKEN}" "${API}/project/${ref}" || true)"
  [[ "${code}" == "200" ]] && jq -r '.id' /tmp/mr_proj.json
  return 0
}

ensure_project() {
  local slug="$1" payload="$2" icon="${3:-}" id code
  id="$(project_id "${slug}")"

  if [[ -z "${id}" ]]; then
    say "Creating project '${slug}'"
    # Modrinth expects multipart/form-data here: a JSON `data` field plus an optional icon file.
    printf '%s' "${payload}" > /tmp/mr_project_payload.json
    ICON_ARGS=()
    if [[ -n "${icon}" && -f "${icon}" ]]; then
      ICON_ARGS=(-F "icon=@${icon};type=image/png")
    fi
    code="$(curl -sS -o /tmp/mr_created.json -w '%{http_code}' -X POST "${API}/project" \
      -H "Authorization: Bearer ${MODRINTH_TOKEN}" -H "User-Agent: ${UA}" \
      -F "data=</tmp/mr_project_payload.json;type=application/json" \
      ${ICON_ARGS[@]+"${ICON_ARGS[@]}"})"
    if [[ "${code}" != "200" ]]; then
      echo "Modrinth said: $(cat /tmp/mr_created.json)" >&2
      if grep -qi 'slug' /tmp/mr_created.json; then
        id="$(project_id "${slug}")"
        if [[ -n "${id}" ]]; then
          say "Using the existing draft project '${slug}' (${id})"
          ENSURED_ID="${id}"
          return 0
        fi
        die "The slug '${slug}' is already taken on Modrinth (by a project this token cannot read). Re-run with: --slug ${slug}-mod"
      fi
      [[ "${code}" == "401" || "${code}" == "403" ]] && die "Token lacks PROJECT_CREATE / PROJECT_WRITE scope."
      die "Project creation failed (HTTP ${code})."
    fi
    id="$(jq -r '.id // empty' /tmp/mr_created.json)"
    CREATED_NOW=1
    if [[ -n "${GITHUB_ACTIONS:-}" ]]; then printf '::notice::Created project %s with id %s\n' "${slug}" "${id}"; fi
    [[ -n "${id}" ]] || die "Project creation returned no id."
  else
    say "Updating project '${slug}' (${id})"
    jq '{body, description, categories, source_url, issues_url, client_side, server_side}' <<< "${payload}" > /tmp/mr_patch.json
    local pcode
    pcode="$(curl -sS -o /tmp/mr_patch_resp.json -w '%{http_code}' -X PATCH "${API}/project/${id}" \
      -H "Authorization: Bearer ${MODRINTH_TOKEN}" -H "User-Agent: ${UA}" \
      -H "Content-Type: application/json" --data-binary @/tmp/mr_patch.json)"
    if [[ "${pcode}" != "204" && "${pcode}" != "200" ]]; then
      warn "Project update failed (HTTP ${pcode}): $(head -c 300 /tmp/mr_patch_resp.json)"
    fi
  fi

  if [[ -n "${id}" && -n "${icon}" && -f "${icon}" && "${CREATED_NOW:-0}" != "1" ]]; then
    say "Uploading icon $(basename "${icon}")"
    curl -sS -o /dev/null -X PATCH "${API}/project/${id}/icon" \
      -H "Authorization: Bearer ${MODRINTH_TOKEN}" -H "User-Agent: ${UA}" \
      -F "icon=@${icon};type=image/png" || warn "Icon upload failed (not fatal)."
  fi
  ENSURED_ID="${id}"
}

dep() {
  local id
  id="$(project_id "$1")"
  [[ -n "${id}" ]] && jq -nc --arg id "${id}" --arg t "$2" '{project_id:$id, dependency_type:$t}'
  return 0
}

upload_version() {
  local pid="$1" name="$2" ver="$3" jar="$4" vtype="$5" deps="$6" gvs="${7:-}" slug="${8:-}" data code
  [[ -n "${gvs}" ]] || gvs="[\"${MC_VERSION}\"]"
  data="$(jq -nc \
    --arg pid "${pid}" --arg name "${name}" --arg ver "${ver}" \
    --arg changelog "$(cat "${CHANGELOG_FILE}")" --argjson gvs "${gvs}" \
    --arg vtype "${vtype}" --argjson deps "${deps}" \
    '{project_id:$pid, name:$name, version_number:$ver, changelog:$changelog,
      dependencies:$deps, game_versions:$gvs, version_type:$vtype, loaders:["fabric"],
      featured:false, environment:"client_only",
      file_parts:["file"], primary_file:"file"}')"
  printf '%s' "${data}" > /tmp/mr_version_data.json

  local attempt=1
  while : ; do
    say "Uploading ${name} ${ver} ($(basename "${jar}"))"
    code="$(curl -sS -o /tmp/mr_ver.json -w '%{http_code}' -X POST "${API}/version" \
      -H "Authorization: Bearer ${MODRINTH_TOKEN}" -H "User-Agent: ${UA}" \
      -F "data=</tmp/mr_version_data.json;type=application/json" \
      -F "file=@${jar};type=application/java-archive")"

    # A version number can only exist once; publish a suffixed one when it is taken.
    if [[ "${code}" == "400" && "${attempt}" == "1" ]] && grep -qi 'already exist\|duplicate\|unique' /tmp/mr_ver.json; then
      warn "Version ${ver} already exists on Modrinth - retrying as ${ver}-2"
      ver="${ver}-2"
      data="$(jq -c --arg ver "${ver}" '.version_number = $ver' <<< "${data}")"
      printf '%s' "${data}" > /tmp/mr_version_data.json
      attempt=2
      continue
    fi
    break
  done

  if [[ "${code}" == "200" ]]; then
    say "Published ${name} ${ver}: https://modrinth.com/mod/${slug:-${pid}}/version/${ver}"
  else
    echo "Modrinth said: $(cat /tmp/mr_ver.json)" >&2
    [[ "${code}" == "401" || "${code}" == "403" ]] && die "Token lacks VERSION_CREATE / VERSION_WRITE scope."
    die "Version upload failed (HTTP ${code})."
  fi
}

# Modrinth requires every version to declare its environment; older uploads may lack it.
# `environment` cannot be changed with PATCH, so such versions are deleted and re-uploaded.
version_ids_without_environment() {
  curl -sS -H "User-Agent: ${UA}" -H "Authorization: Bearer ${MODRINTH_TOKEN}" "${API}/project/$1/version" \
    | jq -r '.[] | select((.environment // "unknown") == "unknown") | "\(.id) \(.version_number)"' 2>/dev/null
}

version_numbers() {
  curl -sS -H "User-Agent: ${UA}" -H "Authorization: Bearer ${MODRINTH_TOKEN}" "${API}/project/$1/version" | jq -r '.[].version_number' 2>/dev/null
}

drop_versions_without_environment() {
  local pid="$1" slug="$2" vid vnum code removed=0
  while read -r vid vnum; do
    [[ -z "${vid}" ]] && continue
    code="$(curl -sS -o /tmp/mr_del.json -w '%{http_code}' -X DELETE "${API}/version/${vid}" \
      -H "Authorization: Bearer ${MODRINTH_TOKEN}" -H "User-Agent: ${UA}")"
    if [[ "${code}" == "204" || "${code}" == "200" ]]; then
      say "Removed version ${vnum} (no environment set) so it can be re-uploaded"
      removed=1
    else
      warn "Could not remove version ${vnum} (HTTP ${code}): $(head -c 150 /tmp/mr_del.json). Add the VERSION_DELETE scope to the token, or delete it on https://modrinth.com/mod/${slug}/versions"
    fi
  done < <(version_ids_without_environment "${pid}")
  return 0
}

# Projects must be created as drafts, then submitted for review after the first version exists.
set_versions_environment() {
  local id="$1" slug="$2" code
  say "Setting client_only environment on all versions of ${slug}"
  code="$(printf '{"client_side":"required","server_side":"unsupported"}' \
    | curl -sS -o /tmp/mr_env.json -w '%{http_code}' -X PATCH "${API}/project/${id}" \
      -H "Authorization: Bearer ${MODRINTH_TOKEN}" -H "User-Agent: ${UA}" \
      -H "Content-Type: application/json" --data-binary @-)"
  if [[ "${code}" != "204" && "${code}" != "200" ]]; then
    warn "Could not set the version environment for ${slug} (HTTP ${code}): $(head -c 300 /tmp/mr_env.json)"
  fi
  return 0
}

submit_for_review() {
  local id="$1" name="$2" slug="$3" code
  say "Submitting ${name} for review"
  code="$(printf '{"status":"processing"}' | curl -sS -o /tmp/mr_submit.json -w '%{http_code}' -X PATCH "${API}/project/${id}" \
    -H "Authorization: Bearer ${MODRINTH_TOKEN}" -H "User-Agent: ${UA}" \
    -H "Content-Type: application/json" --data-binary @-)"
  if [[ "${code}" == "204" || "${code}" == "200" ]]; then
    say "${name} submitted for review"
  else
    warn "Could not submit ${name} automatically (HTTP ${code}): $(head -c 200 /tmp/mr_submit.json)"
    warn "Open https://modrinth.com/mod/${slug}/settings and click 'Submit for review'."
  fi
}

# ---------------------------------------------------------------- HakuLib
LIB_ID=""
if [[ -z "${SKIP_HAKULIB:-}" ]]; then
  LIB_BODY="$(cat "${ROOT}/modrinth/hakulib-description.md" 2>/dev/null || echo 'Shared Fabric 26.3 library mod.')"
  LIB_PAYLOAD="$(jq -nc --arg slug "${LIB_SLUG}" --arg body "${LIB_BODY}" --argjson cats "${CATS_LIB}" \
    '{slug:$slug, title:"HakuLib", project_type:"mod", initial_versions:[], gallery_items:[], is_draft:true,
      description:"Shared Fabric 26.3 library mod: universal SDL3 controller support, borderless window layout and config utilities.",
      body:$body, categories:$cats, client_side:"required", server_side:"unsupported", license_id:"MIT",
      source_url:"https://github.com/Charoghchi/splitscreen-lan",
      issues_url:"https://github.com/Charoghchi/splitscreen-lan/issues"}')"
  if [[ -n "${MODRINTH_HAKULIB_PROJECT_ID:-}" || -n "${PROP_LIB_ID:-}" ]]; then
    LIB_ID="${MODRINTH_HAKULIB_PROJECT_ID:-${PROP_LIB_ID}}"
  else
    ensure_project "${LIB_SLUG}" "${LIB_PAYLOAD}" "${ICON_LIB}"
    LIB_ID="${ENSURED_ID}"
  fi
fi

# ---------------------------------------------------------------- main project
DEPS="$( {
  dep "fabric-api" "required"
  [[ -n "${LIB_ID}" ]] && jq -nc --arg id "${LIB_ID}" '{project_id:$id, dependency_type:"required"}'
  dep "modmenu" "optional"
} | jq -sc '.' )"

MAIN_PAYLOAD="$(jq -nc --arg slug "${MAIN_SLUG}" --arg body "$(cat "${BODY_FILE}")" --argjson cats "${CATS_MAIN}" \
  '{slug:$slug, title:"Splitscreen LAN", project_type:"mod", initial_versions:[], gallery_items:[], is_draft:true,
    description:"a Simple Mod Designed For Splitscreening.",
    body:$body, categories:$cats, client_side:"required", server_side:"unsupported", license_id:"MIT",
    source_url:"https://github.com/Charoghchi/splitscreen-lan",
    issues_url:"https://github.com/Charoghchi/splitscreen-lan/issues"}')"

if [[ -n "${MODRINTH_PROJECT_ID:-}" || -n "${PROP_MAIN_ID:-}" ]]; then
  MAIN_ID="${MODRINTH_PROJECT_ID:-${PROP_MAIN_ID}}"
else
  ensure_project "${MAIN_SLUG}" "${MAIN_PAYLOAD}" "${ICON_MAIN}"
  MAIN_ID="${ENSURED_ID}"
fi

# Version numbers: the build that matches gradle.properties keeps the plain
# version (0.2.0a); every other Minecraft version gets "+mc<ver>" (0.2.0a+mc26.2)
# so the numbers stay unique on Modrinth.
version_for() { # <base version> <minecraft version> <override>
  local base="$1" mc="$2" override="$3" num
  num="${override:-${base}}"
  if [[ "${MULTI:-0}" == "1" && "${mc}" != "${MC_VERSION}" ]]; then
    printf '%s+mc%s' "${num}" "${mc}"
  else
    printf '%s' "${num}"
  fi
}

# Returns the version number to use. An existing number is skipped when
# --skip-existing is set (tag runs), otherwise published as "<number>-2".
free_version_number() { # <project id> <wanted number>
  if grep -qx "$2" <<< "$(version_numbers "$1")"; then
    if [[ "${SKIP_EXISTING}" == "1" ]]; then
      printf ''
      return 0
    fi
    warn "Version $2 already exists on Modrinth - publishing $2-2 instead."
    printf '%s-2' "$2"
  else
    printf '%s' "$2"
  fi
}

[[ -n "${LIB_ID}" ]] && drop_versions_without_environment "${LIB_ID}" "${LIB_SLUG}"
drop_versions_without_environment "${MAIN_ID}" "${MAIN_SLUG}"

LIB_DEPS="$(dep "fabric-api" "required" | jq -sc '.')"

for i in "${!PAIR_MC[@]}"; do
  mc="${PAIR_MC[$i]}"
  if [[ "${UNIFIED_JAR}" != "1" ]]; then
    if ! jq -e --arg v "${mc}" 'any(.[]; .version == $v)' <<< "${TAGS}" >/dev/null 2>&1; then
      warn "Modrinth does not list Minecraft ${mc} yet - skipping that build."
      warn "Add the game version on https://modrinth.com/mod/${MAIN_SLUG}/settings, then re-run."
      continue
    fi
    gvs="$(expand_game_versions "${mc}")"
  else
    gvs="$(unified_game_versions)"
  fi
  say "Minecraft ${mc} -> game versions ${gvs}"

  if [[ -n "${LIB_ID}" && -n "${PAIR_LIB[$i]:-}" ]]; then
    libver="$(free_version_number "${LIB_ID}" "$(version_for "${HAKULIB_VERSION}" "${mc}" "${LIB_VER_OVERRIDE}")")"
    if [[ -z "${libver}" ]]; then
      notice "HakuLib ${HAKULIB_VERSION} for Minecraft ${mc} already exists on Modrinth - skipped."
    else
      upload_version "${LIB_ID}" "HakuLib" "${libver}" "${PAIR_LIB[$i]}" "release" "${LIB_DEPS}" "${gvs}" "${LIB_SLUG}"
    fi
  fi

  mainver="$(free_version_number "${MAIN_ID}" "$(version_for "${MOD_VERSION}" "${mc}" "${VER_OVERRIDE}")")"
  if [[ -z "${mainver}" ]]; then
    notice "Splitscreen LAN ${MOD_VERSION} for Minecraft ${mc} already exists on Modrinth - skipped."
  else
    upload_version "${MAIN_ID}" "Splitscreen LAN" "${mainver}" "${PAIR_MAIN[$i]}" "${VERSION_TYPE}" "${DEPS}" "${gvs}" "${MAIN_SLUG}"
  fi
done

report_status() {
  local id="$1" slug="$2" st req env vers left
  st="$(curl -sS -H "User-Agent: ${UA}" -H "Authorization: Bearer ${MODRINTH_TOKEN}" "${API}/project/${id}" | jq -r '.status // "?"')"
  req="$(curl -sS -H "User-Agent: ${UA}" -H "Authorization: Bearer ${MODRINTH_TOKEN}" "${API}/project/${id}" | jq -r '.requested_status // "-"')"
  env="$(curl -sS -H "User-Agent: ${UA}" -H "Authorization: Bearer ${MODRINTH_TOKEN}" "${API}/project/${id}" | jq -r '(.environment // []) | join(",")')"
  vers="$(curl -sS -H "User-Agent: ${UA}" -H "Authorization: Bearer ${MODRINTH_TOKEN}" "${API}/project/${id}/version" \
    | jq -r '[.[] | "\(.version_number)=\(.environment // "unknown")"] | join(" ")')"
  notice "project ${slug}: status=${st} requested=${req} environment=${env:-none} versions=${vers:-none}"
  [[ "${st}" == "draft" ]] && warn "Project ${slug} is still a draft - submission did not go through."
  left="$(version_ids_without_environment "${id}")"
  [[ -n "${left}" ]] && warn "Project ${slug} still has versions with an unset environment: $(echo ${left} | tr '\n' ' ')"
  return 0
}

if [[ -n "${LIB_ID}" ]]; then
  set_versions_environment "${LIB_ID}" "${LIB_SLUG}"
  submit_for_review "${LIB_ID}" "HakuLib" "${LIB_SLUG}"
fi

set_versions_environment "${MAIN_ID}" "${MAIN_SLUG}"
submit_for_review "${MAIN_ID}" "Splitscreen LAN" "${MAIN_SLUG}"

report_status "${LIB_ID:-}" "${LIB_SLUG}"
report_status "${MAIN_ID}" "${MAIN_SLUG}"

say "Done -> https://modrinth.com/mod/${MAIN_SLUG}"
