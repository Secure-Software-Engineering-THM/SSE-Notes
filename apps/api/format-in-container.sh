#!/usr/bin/env bash
# Run from Git Bash or a Linux shell. Only formatted Java and Checkstyle XML
# files are copied back to the working tree.
set -euo pipefail
cd "$(dirname "$0")"
export MSYS_NO_PATHCONV=1
temporary_dir=$(mktemp -d .spotless-XXXXXX)
container_id=
cleanup() {
  if [[ -n "$container_id" ]]; then
    docker rm -f "$container_id" >/dev/null 2>&1 || true
  fi
  rm -rf -- "$temporary_dir"
}
trap cleanup EXIT

mkdir -p "$temporary_dir/original"
cp -R src config "$temporary_dir/original/"

container_id=$(docker run -d --rm eclipse-temurin:21-jdk sh -c 'sleep 3600')
docker exec "$container_id" mkdir -p /workspace
docker cp build.gradle.kts "$container_id:/workspace/build.gradle.kts"
docker cp settings.gradle.kts "$container_id:/workspace/settings.gradle.kts"
docker cp gradlew "$container_id:/workspace/gradlew"
docker cp gradle "$container_id:/workspace/gradle"
docker cp "$temporary_dir/original/config" "$container_id:/workspace/config"
docker cp "$temporary_dir/original/src" "$container_id:/workspace/src"
docker exec -w /workspace "$container_id" sh ./gradlew --no-daemon spotlessApply
docker cp "$container_id:/workspace/src" "$temporary_dir/"
docker cp "$container_id:/workspace/config" "$temporary_dir/"

while IFS= read -r -d '' formatted; do
  relative=${formatted#"$temporary_dir/"}
  if ! cmp -s -- "$formatted" "$temporary_dir/original/$relative"; then
    if ! cmp -s -- "$relative" "$temporary_dir/original/$relative"; then
      printf 'File changed during formatting: %s
' "$relative" >&2
      exit 1
    fi
    cp -- "$formatted" "$relative"
    printf 'Formatted %s\n' "$relative"
  fi
done < <(
  find "$temporary_dir/src" -type f -name '*.java' -print0
  find "$temporary_dir/config/checkstyle" -type f -name '*.xml' -print0
)
