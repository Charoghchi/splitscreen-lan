#!/usr/bin/env bash
#
# Publishes Splitscreen LAN (and the HakuLib dependency) to CurseForge.
#
# Usage:
#   CURSEFORGE_TOKEN=xxxx scripts/publish-curseforge.sh --mc 26.3
#   CURSEFORGE_TOKEN=xxxx scripts/publish-curseforge.sh                # uses minecraft_version from gradle.properties
#   CURSEFORGE_TOKEN=xxxx scripts/publish-curseforge.sh --check        # token + game versions + jars, nothing uploaded
#   CURSEFORGE_TOKEN=xxxx scripts/publish-curseforge.sh --list-versions 26
#
# Environment / gradle.properties:
#   CURSEFORGE_TOKEN              CurseForge author token (authors.curseforge.com -> API Tokens)
#   CURSEFORGE_PROJECT_ID         numeric id of the Splitscreen LAN project
#   CURSEFORGE_HAKULIB_PROJECT_ID numeric id of the HakuLib project
#   (the two ids can also live in gradle.properties, see curseforge_project_id)
#
# Requirements: bash, curl, jq
#
set -uo pipefail

ENDPOINT="${CURSEFORGE_ENDPOINT:-https://minecraft.curseforge.com}"
UA="Charoghchi/splitscreen-lan (https://github.com/Charoghchi/splitscreen-lan)"
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

prop() { sed -n "s/^$1=//p" "${ROOT}/gradle.properties" 2>/dev/null | head -n 1; }

MOD_VERSION="$(prop mod_version)"
HAKULIB_VERSION="$(prop hakulib_version)"
MC_VERSION="$(prop minecraft_version)"

# Version scheme: 0.1.0a / 0.1.0a.1 (alpha), 0.2.0b (beta), anything else = release.
version_type_of() {
  case "$1" in
    *alpha*|*[0-9]a|*[0-9]a.[0-9]*) echo alpha ;;
    *beta*|*[0-9]b|*[0-9]b.[0-9]*) echo beta ;;
    *) echo release ;;
  esac
}

VERSION_TYPE=""
MAIN_SLUG="${CURSEFORGE_SLUG:-$(prop curseforge_slug)}"
LIB_SLUG="${CURSEFORGE_HAKULIB_SLUG:-$(prop curseforge_hakulib_slug)}"
MAIN_ID="${CURSEFORGE_PROJECT_ID:-$(prop curseforge_project_id)}"
LIB_ID="${CURSEFORGE_HAKULIB_PROJECT_ID:-$(prop curseforge_hakulib_project_id)}"
CHANGELOG_FILE="${ROOT}/modrinth/CHANGELOG.md"
CHECK_ONLY=0
LIST_VERSIONS=0
LIST_FILTER=""
ALLOW_MISSING=0
WITH_CLIENT_TAG=1
SKIP_HAKULIB=0
JAR_MAIN=""
JAR_LIB=""

while [[ $# -gt 0 ]]; do
  case "$1" in
    --mc|--game-version) MC_VERSION="${2:-}"; shift 2 ;;
    --version) MOD_VERSION="${2:-}"; shift 2 ;;
    --lib-version) HAKULIB_VERSION="${2:-}"; shift 2 ;;
    --version-type) VERSION_TYPE="${2:-}"; shift 2 ;;
    --jar) JAR_MAIN="${2:-}"; shift 2 ;;
    --hakulib-jar) JAR_LIB="${2:-}"; shift 2 ;;
    --changelog) CHANGELOG_FILE="${2:-}"; shift 2 ;;
    --project-id) MAIN_ID="${2:-}"; shift 2 ;;
    --hakulib-project-id) LIB_ID="${2:-}"; shift 2 ;;
    --slug) MAIN_SLUG="${2:-}"; shift 2 ;;
    --hakulib-slug) LIB_SLUG="${2:-}"; shift 2 ;;
    --skip-hakulib) SKIP_HAKULIB=1; shift ;;
    --check|--dry-run) CHECK_ONLY=1; shift ;;
    --list-versions)
      LIST_VERSIONS=1; shift
      if [[ $# -gt 0 && "${1:0:1}" != "-" ]]; then LIST_FILTER="$1"; shift; fi
      ;;
    --allow-missing-game-version) ALLOW_MISSING=1; shift ;;
    --no-client-tag) WITH_CLIENT_TAG=0; shift ;;
    -h|--help) sed -n '2,17p' "$0"; exit 0 ;;
    *) echo "Unknown option: $1" >&2; exit 1 ;;
  esac
done

[[ -n "${VERSION_TYPE}" ]] || VERSION_TYPE="$(version_type_of "${MOD_VERSION}")"
LIB_VERSION_TYPE="$(version_type_of "${HAKULIB_VERSION}")"

say()    { printf '\033[1;36m==>\033[0m %s\n' "$*"; }
notice() {
  if [[ -n "${GITHUB_ACTIONS:-}" ]]; then printf '::notice::%s\n' "$(printf '%s' "$*" | tr '\n' ' ')"; fi
  printf '\033[1;35m[i]\033[0m %s\n' "$*"
}
warn() {
  if [[ -n "${GITHUB_ACTIONS:-}" ]]; then printf '::warning::%s\n' "$(printf '%s' "$*" | tr '\n' ' ')"; fi
  printf '\033[1;33m[!]\033[0m %s\n' "$*" >&2
}
die() {
  if [[ -n "${GITHUB_ACTIONS:-}" ]]; then printf '::error::%s\n' "$(printf '%s' "$*" | tr '\n' ' ')"; fi
  printf '\033[1;31m[x]\033[0m %s\n' "$*" >&2
  exit 1
}

# ---------------------------------------------------------------- token check
TOKEN="${CURSEFORGE_TOKEN:-${CF_API_TOKEN:-}}"
[[ -n "${TOKEN}" ]] || die "Set CURSEFORGE_TOKEN to your CurseForge author token (https://authors.curseforge.com/#/settings/api-tokens)."
CLEAN_TOKEN="$(printf '%s' "${TOKEN}" | tr -d '\r\n' | sed -e 's/^[[:space:]"'"'"']*//' -e 's/[[:space:]"'"'"']*$//')"
if [[ "${CLEAN_TOKEN}" != "${TOKEN}" ]]; then
  warn "Removed quotes/whitespace from the token (length ${#TOKEN} -> ${#CLEAN_TOKEN})."
  TOKEN="${CLEAN_TOKEN}"
fi
say "Token: ${#TOKEN} chars, starts with '${TOKEN:0:4}'"
[[ ${#TOKEN} -ge 20 ]] || warn "CurseForge author tokens are long strings - double-check you did not paste the Core API key instead."
if [[ "${TOKEN}" =~ ^[0-9]+$ ]]; then
  warn "CURSEFORGE_TOKEN is all digits - that looks like a *project id*."
  warn "The token comes from authors.curseforge.com -> API Tokens (a UUID, e.g. 83f3811d-....); the project id is a plain number."
fi

# ---------------------------------------------------------------- game versions
# The upload API needs numeric game-version ids, and the ids differ per game.
# Fetching the list also validates the token in one shot.
say "Fetching the CurseForge game version list"
HTTP="$(curl -sS -o /tmp/cf_versions.json -w '%{http_code}' -H "X-Api-Token: ${TOKEN}" -H "User-Agent: ${UA}" \
  "${ENDPOINT}/api/game/versions" || echo 000)"
case "${HTTP}" in
  200) ;;
  401|403)
    die "CurseForge rejected the token (HTTP ${HTTP}). Make sure it is an *author* token from https://authors.curseforge.com/#/settings/api-tokens, not a Core API key from console.curseforge.com."
    ;;
  000) die "Cannot reach ${ENDPOINT} - check your internet connection / proxy." ;;
  404) die "${ENDPOINT}/api/game/versions returned 404. Override the host with CURSEFORGE_ENDPOINT (for example https://www.curseforge.com)." ;;
  *) die "GET /api/game/versions failed (HTTP ${HTTP}): $(head -c 300 /tmp/cf_versions.json | tr '\n' ' ')" ;;
esac
[[ "$(jq -r 'if type == "array" then length else 0 end' /tmp/cf_versions.json 2>/dev/null)" != "0" ]] \
  || die "The game version list came back empty - the token may be valid but not attached to a Minecraft author account."

# Version *types* (Minecraft / Modloader / Java ...) let us disambiguate the
# duplicate names the Minecraft endpoint is famous for ("1.12" exists 5+ times).
curl -sS -o /tmp/cf_types.json -H "X-Api-Token: ${TOKEN}" -H "User-Agent: ${UA}" \
  "${ENDPOINT}/api/game/version-types" >/dev/null 2>&1 || true
if ! jq -e 'type == "array" and length > 0' /tmp/cf_types.json >/dev/null 2>&1; then
  warn "Could not read the version-type list - falling back to plain name matching."
  echo '[]' > /tmp/cf_types.json
fi

type_names_json() {
  jq -c 'map({(.id|tostring): ((.slug // "") + " " + (.name // ""))}) | add // {}' /tmp/cf_types.json 2>/dev/null || echo '{}'
}
TYPES_JSON="$(type_names_json)"

if [[ "${LIST_VERSIONS}" == "1" ]]; then
  say "Game versions matching '${LIST_FILTER}' (name  id  type)"
  jq -r --argjson t "${TYPES_JSON}" --arg f "${LIST_FILTER}" '
    .[] | select($f == "" or (.name | ascii_downcase | contains($f | ascii_downcase)))
    | "\(.name)\t\(.id)\t\($t[(.gameVersionTypeID|tostring)] // "?")"' /tmp/cf_versions.json | sort -u | head -n 120
  exit 0
fi

# resolve_ids <version name> [minecraft]
resolve_ids() {
  local name="$1" hint="${2:-any}" ids filtered
  ids="$(jq -r --arg n "${name}" '[ .[] | select(.name == $n) | .id ] | join(",")' /tmp/cf_versions.json 2>/dev/null)"
  if [[ -n "${ids}" && "${hint}" == "minecraft" ]]; then
    filtered="$(jq -r --arg n "${name}" --argjson t "${TYPES_JSON}" '
      [ .[] | select(.name == $n)
        | select((($t[(.gameVersionTypeID|tostring)] // "") | ascii_downcase | test("minecraft"))) | .id ] | join(",")' \
      /tmp/cf_versions.json 2>/dev/null)"
    [[ -n "${filtered}" ]] && ids="${filtered}"
  fi
  printf '%s' "${ids}"
}

IDS=()
ID_MC="$(resolve_ids "${MC_VERSION}" minecraft)"
if [[ -z "${ID_MC}" ]]; then
  CLOSE="$(jq -r --arg n "${MC_VERSION}" \
    '[ .[] | select((.name | ascii_downcase | startswith(($n | ascii_downcase | split(".")[0]))) ) | .name ] | unique | .[0:12] | join(", ")' \
    /tmp/cf_versions.json 2>/dev/null)"
  if [[ "${ALLOW_MISSING}" == "1" ]]; then
    warn "CurseForge has no game version named '${MC_VERSION}' yet - skipping this build."
    warn "Report it here and it usually appears within a few days: https://support.curseforge.com (Game Version request)"
    warn "Meanwhile the closest listed versions are: ${CLOSE:-none}"
    exit 0
  fi
  die "CurseForge does not list Minecraft '${MC_VERSION}' as a game version. Closest listed: ${CLOSE:-none}. Add --allow-missing-game-version to skip instead of failing, or check the exact names with: $0 --list-versions 26"
fi

ID_FABRIC="$(resolve_ids Fabric any)"
[[ -n "${ID_FABRIC}" ]] || die "CurseForge has no 'Fabric' game version entry - cannot tag the mod loader. Check: $0 --list-versions fabric"
ID_JAVA="$(resolve_ids "Java 25" any)"
ID_CLIENT=""
[[ "${WITH_CLIENT_TAG}" == "1" ]] && ID_CLIENT="$(resolve_ids Client any)"

IDS=("${ID_MC}" "${ID_FABRIC}")
[[ -n "${ID_JAVA}" ]] && IDS+=("${ID_JAVA}")
[[ -n "${ID_CLIENT}" ]] && IDS+=("${ID_CLIENT}")
IDS_JSON="[$(IFS=,; echo "${IDS[*]}")]"

say "Game versions -> ids ${IDS_JSON}  (Minecraft ${MC_VERSION}, Fabric$([[ -n "${ID_JAVA}" ]] && echo ", Java 25")$([[ -n "${ID_CLIENT}" ]] && echo ", Client"))"
[[ -z "${ID_JAVA}" ]] && warn "'Java 25' is not a CurseForge game version yet - the file is tagged without it (harmless)."
[[ -z "${ID_CLIENT}" ]] && warn "'Client' is not available for this game - the file is tagged without the Client environment."

# ---------------------------------------------------------------- jars
pick_jar() {
  find "$1" -maxdepth 1 -name "$2" ! -name '*-sources.jar' ! -name '*-dev.jar' 2>/dev/null | head -n 1
}
JAR_MAIN="${JAR_MAIN:-$(pick_jar "${ROOT}/build/libs" "splitscreen-lan-*.jar")}"
JAR_LIB="${JAR_LIB:-$(pick_jar "${ROOT}/hakulib/build/libs" "hakulib-*.jar")}"

say "Splitscreen LAN ${MOD_VERSION} (${VERSION_TYPE}) | HakuLib ${HAKULIB_VERSION} (${LIB_VERSION_TYPE}) | Minecraft ${MC_VERSION}"
say "Main jar:    ${JAR_MAIN:-<not built>}"
say "HakuLib jar: ${JAR_LIB:-<not built>}"

# ---------------------------------------------------------------- project ids
# The upload endpoint takes the *numeric* project id in the URL. Slugs, UUIDs and
# anything else are rejected, so a value that is not a number is resolved through
# the project slug first and only then complained about.
CFWIDGET="${CFWIDGET_ENDPOINT:-https://api.cfwidget.com}"

lookup_project_id_by_slug() { # <slug> -> numeric id or empty
  local slug="$1" body
  [[ -n "${slug}" ]] || return 0
  body="$(curl -sS -m 25 -H "User-Agent: ${UA}" "${CFWIDGET}/minecraft/mc-mods/${slug}" 2>/dev/null)"
  jq -r 'if type == "object" then (.id // empty | tostring) else empty end' <<< "${body}" 2>/dev/null | head -n 1
}

# Sets RESOLVED_ID (runs in the main shell so that die() really stops the script).
resolve_project_id() { # <label> <raw id> <slug> <env var> <prop name>
  local label="$1" raw="$2" slug="$3" envvar="$4" propname="$5" looked=""
  RESOLVED_ID=""
  if [[ "${raw}" =~ ^[0-9]+$ ]]; then RESOLVED_ID="${raw}"; return 0; fi

  if [[ -n "${raw}" ]]; then
    warn "${label}: '${raw}' is not a numeric CurseForge project id - ids are always numbers, never UUIDs or slugs."
    if [[ "${raw}" =~ ^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$ ]]; then
      warn "${label}: that is UUID-shaped, so it looks like the CurseForge *API token*."
      warn "Put the token in CURSEFORGE_TOKEN (a secret) and the number shown as Project ID in CURSEFORGE_PROJECT_ID."
    fi
  fi
  if [[ -n "${slug}" ]]; then
    say "Looking up the numeric id of the '${slug}' slug on ${CFWIDGET}"
    looked="$(lookup_project_id_by_slug "${slug}")"
  fi
  if [[ "${looked}" =~ ^[0-9]+$ ]]; then
    notice "${label}: slug '${slug}' resolved to project id ${looked}"
    RESOLVED_ID="${looked}"
    return 0
  fi

  if [[ "${CHECK_ONLY}" == "1" ]]; then
    warn "${label}: no usable project id ($([ -n "${raw}" ] && echo "got '${raw}'" || echo "unset"), slug '${slug:-unset}')."
    return 0
  fi
  die "${label}: no numeric CurseForge project id.
  Where to find it: open the project in https://authors.curseforge.com and copy the number next to
  "Project ID" (the same number sits in the right-hand info box of the public project page).
  Then set the ${envvar} secret or ${propname} in gradle.properties.
  If you also have the slug right, set ${propname%_project_id}_slug / the slug option and this script
  will resolve the number for you - CurseForge has no API to create or look up projects otherwise."
}

resolve_project_id "Splitscreen LAN" "${MAIN_ID}" "${MAIN_SLUG}" "CURSEFORGE_PROJECT_ID" "curseforge_project_id"
MAIN_ID="${RESOLVED_ID}"
if [[ "${SKIP_HAKULIB}" == "0" ]]; then
  resolve_project_id "HakuLib" "${LIB_ID}" "${LIB_SLUG}" "CURSEFORGE_HAKULIB_PROJECT_ID" "curseforge_hakulib_project_id"
  LIB_ID="${RESOLVED_ID}"
fi

if [[ "${CHECK_ONLY}" == "1" ]]; then
  say "Check complete - nothing uploaded."
  exit 0
fi

[[ -f "${JAR_MAIN:-}" ]] || die "Main jar not found - run 'gradle build' first (or pass --jar <path>)."
if [[ "${SKIP_HAKULIB}" == "0" && ! -f "${JAR_LIB:-}" ]]; then
  die "HakuLib jar not found - run 'gradle build' first (or pass --hakulib-jar <path> / --skip-hakulib)."
fi

[[ -n "${MAIN_ID}" ]] || die "Splitscreen LAN: no numeric CurseForge project id (see the message above)."
if [[ "${SKIP_HAKULIB}" == "0" ]] && [[ -z "${LIB_ID}" ]]; then
  die "HakuLib: no numeric CurseForge project id (see the message above)."
fi

# ---------------------------------------------------------------- changelog
[[ -f "${CHANGELOG_FILE}" ]] || die "Changelog not found: ${CHANGELOG_FILE}"
CHANGELOG_TEXT="$(cat "${CHANGELOG_FILE}")

**Minecraft ${MC_VERSION} build** (Fabric, Java 25+)"
CHANGELOG_CHARS="${#CHANGELOG_TEXT}"
if [[ ${CHANGELOG_CHARS} -gt 4800 ]]; then
  warn "Changelog is ${CHANGELOG_CHARS} chars - CurseForge truncates long changelogs. Trim modrinth/CHANGELOG.md."
fi

# ---------------------------------------------------------------- relations
dep_json() { # dep_json <slug> <type> ...
  local out='[]' slug type
  while [[ $# -ge 2 ]]; do
    slug="$1"; type="$2"; shift 2
    [[ -n "${slug}" ]] || continue
    out="$(jq -c --arg s "${slug}" --arg t "${type}" '. + [{slug:$s, type:$t}]' <<< "${out}")"
  done
  printf '%s' "${out}"
}

REL_MAIN="$(dep_json "fabric-api" "requiredDependency" "${LIB_SLUG}" "requiredDependency")"
REL_LIB="$(dep_json "fabric-api" "requiredDependency")"

# ---------------------------------------------------------------- upload
write_meta() { # write_meta <display name> <release type> <relations json>
  jq -nc --arg cl "${CHANGELOG_TEXT}" --arg dn "$1" --arg rt "$2" --argjson gv "${IDS_JSON}" --argjson rel "$3" \
    '{changelog:$cl, changelogType:"markdown", displayName:$dn, releaseType:$rt, gameVersions:$gv}
     + (if ($rel | length) > 0 then {relations:{projects:$rel}} else {} end)' > /tmp/cf_meta.json
}

post_upload() { # post_upload <project id> <jar>; result in CF_CODE
  CF_CODE="$(curl -sS -o /tmp/cf_upload.json -w '%{http_code}' -X POST \
    "${ENDPOINT}/api/projects/$1/upload-file" \
    -H "X-Api-Token: ${TOKEN}" -H "User-Agent: ${UA}" \
    -F "metadata=</tmp/cf_meta.json;type=application/json" \
    -F "file=@$2;type=application/java-archive" || echo 000)"
}

upload_file() { # upload_file <project id> <jar> <display name> <release type> <relations json>
  local pid="$1" jar="$2" dn="$3" rt="$4" rel="${5:-[]}" fid body
  write_meta "${dn}" "${rt}" "${rel}"
  say "Uploading $(basename "${jar}") -> project ${pid} (${rt})"
  post_upload "${pid}" "${jar}"

  if [[ ! "${CF_CODE}" =~ ^2 ]] && [[ "$(jq 'length' <<< "${rel}" 2>/dev/null)" != "0" ]]; then
    warn "Upload failed (HTTP ${CF_CODE}): $(head -c 300 /tmp/cf_upload.json | tr '\n' ' ')"
    warn "Retrying without dependency relations - a relation needs the other project to exist with exactly that slug."
    write_meta "${dn}" "${rt}" "[]"
    post_upload "${pid}" "${jar}"
  fi

  if [[ ! "${CF_CODE}" =~ ^2 ]]; then
    body="$(head -c 400 /tmp/cf_upload.json | tr '\n' ' ')"
    case "${CF_CODE}" in
      401|403) die "CurseForge rejected the token (HTTP ${CF_CODE}): ${body}" ;;
      400)
        if grep -qi 'gametype\|gamevariant\|gameversion' <<< "${body}"; then
          die "CurseForge rejected the game versions ${IDS_JSON}: ${body}
  Run '$0 --list-versions ${MC_VERSION}' to see the exact names it accepts."
        fi
        die "CurseForge rejected the upload (HTTP 400): ${body}"
        ;;
      413) die "The jar is too large for CurseForge (HTTP 413)." ;;
      *) die "Upload of $(basename "${jar}") to project ${pid} failed (HTTP ${CF_CODE}): ${body}" ;;
    esac
  fi

  fid="$(jq -r '.id // empty' /tmp/cf_upload.json 2>/dev/null)"
  say "Done - file id ${fid:-unknown}"
  notice "CurseForge project ${pid}: $(basename "${jar}") uploaded (file id ${fid:-?}), MC ${MC_VERSION}"
  [[ -n "${fid}" ]] || warn "CurseForge answered without a file id - check the project page."
  return 0
}

# ---------------------------------------------------------------- publish
if [[ "${SKIP_HAKULIB}" == "0" ]]; then
  upload_file "${LIB_ID}" "${JAR_LIB}" \
    "HakuLib ${HAKULIB_VERSION} for Minecraft ${MC_VERSION} (Fabric)" \
    "${LIB_VERSION_TYPE}" "${REL_LIB}"
fi

upload_file "${MAIN_ID}" "${JAR_MAIN}" \
  "Splitscreen LAN ${MOD_VERSION} for Minecraft ${MC_VERSION} (Fabric)" \
  "${VERSION_TYPE}" "${REL_MAIN}"

say "All uploads finished."
[[ -n "${MAIN_SLUG}" ]] && say "Splitscreen LAN files: https://www.curseforge.com/minecraft/mc-mods/${MAIN_SLUG}/files"
[[ "${SKIP_HAKULIB}" == "0" && -n "${LIB_SLUG}" ]] && say "HakuLib files:         https://www.curseforge.com/minecraft/mc-mods/${LIB_SLUG}/files"
notice "CurseForge uploads go through moderation - the files appear on the site once approved."
