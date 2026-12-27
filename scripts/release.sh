#!/usr/bin/env bash
# 本机签名构建正式 APK，再发布到 GitHub Releases。
# 签名密钥与密码只留在本机，不走 GitHub Actions 云端构建。
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

DRY_RUN=0
SKIP_TESTS=0
NOTES=""
NOTES_FILE=""

usage() {
  cat <<'EOF'
用法: ./scripts/release.sh [选项]

在本机完成单元测试、正式签名打包，再把 APK 发布到 GitHub Releases。
签名密钥 walkonline-release.jks 与密码只保留在本机，不会上传仓库。

选项:
  --dry-run          只测试并打包，不打 tag、不推送、不创建 Release
  --skip-tests       跳过单元测试
  --notes TEXT       自定义 Release 说明
  --notes-file FILE  从文件读取 Release 说明
  -h, --help         显示帮助

发布前请先把 versionCode / versionName 写进 app/build.gradle.kts，
并确保工作区干净、当前提交已经（或即将）出现在 GitHub。
EOF
}

die() {
  echo "错误: $*" >&2
  exit 1
}

need_cmd() {
  command -v "$1" >/dev/null 2>&1 || die "缺少命令: $1"
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    --dry-run) DRY_RUN=1; shift ;;
    --skip-tests) SKIP_TESTS=1; shift ;;
    --notes)
      [[ $# -ge 2 ]] || die "--notes 需要一段说明文字"
      NOTES="$2"
      shift 2
      ;;
    --notes-file)
      [[ $# -ge 2 ]] || die "--notes-file 需要文件路径"
      NOTES_FILE="$2"
      shift 2
      ;;
    -h|--help) usage; exit 0 ;;
    *) die "未知参数: $1（用 --help 查看用法）" ;;
  esac
done

need_cmd git
need_cmd java
need_cmd shasum
[[ -x ./gradlew ]] || die "找不到可执行的 ./gradlew"

if [[ "$DRY_RUN" -eq 0 ]]; then
  need_cmd gh
  gh auth status >/dev/null 2>&1 || die "请先执行 gh auth login"
fi

GRADLE_FILE="app/build.gradle.kts"
[[ -f "$GRADLE_FILE" ]] || die "找不到 $GRADLE_FILE"

VERSION_NAME="$(sed -n 's/.*versionName[[:space:]]*=[[:space:]]*"\([^"]*\)".*/\1/p' "$GRADLE_FILE" | head -n 1)"
VERSION_CODE="$(sed -n 's/.*versionCode[[:space:]]*=[[:space:]]*\([0-9][0-9]*\).*/\1/p' "$GRADLE_FILE" | head -n 1)"
[[ -n "$VERSION_NAME" ]] || die "无法从 $GRADLE_FILE 读取 versionName"
[[ -n "$VERSION_CODE" ]] || die "无法从 $GRADLE_FILE 读取 versionCode"

TAG="v${VERSION_NAME}"
APK_NAME="kaijiang-${TAG}.apk"
DIST_DIR="$ROOT/dist"
DIST_APK="$DIST_DIR/$APK_NAME"
RELEASE_APK="$ROOT/app/build/outputs/apk/release/app-release.apk"
KEYSTORE="$ROOT/walkonline-release.jks"

[[ -f "$KEYSTORE" ]] || die "找不到签名密钥 $KEYSTORE（覆盖升级必须用同一把密钥）"

signing_value() {
  local key="$1"
  local value=""
  if [[ -f "$ROOT/local.properties" ]]; then
    value="$(sed -n "s/^${key}=//p" "$ROOT/local.properties" | tail -n 1)"
  fi
  if [[ -z "$value" ]]; then
    value="${!key:-}"
  fi
  printf '%s' "$value"
}

STORE_PASSWORD="$(signing_value WALKONLINE_STORE_PASSWORD)"
KEY_ALIAS="$(signing_value WALKONLINE_KEY_ALIAS)"
KEY_PASSWORD="$(signing_value WALKONLINE_KEY_PASSWORD)"
[[ -n "$STORE_PASSWORD" && -n "$KEY_ALIAS" && -n "$KEY_PASSWORD" ]] \
  || die "请在 local.properties 或环境变量中配置 WALKONLINE_STORE_PASSWORD / WALKONLINE_KEY_ALIAS / WALKONLINE_KEY_PASSWORD"

if [[ "$DRY_RUN" -eq 0 ]]; then
  if [[ -n "$(git status --porcelain)" ]]; then
    die "工作区不干净。请先提交全部改动，再发布 Release。"
  fi

  CURRENT_BRANCH="$(git rev-parse --abbrev-ref HEAD)"
  [[ "$CURRENT_BRANCH" != "HEAD" ]] || die "当前处于 detached HEAD，请切回分支后再发布"

  if git rev-parse "$TAG" >/dev/null 2>&1; then
    die "本地已存在 tag $TAG。请先提升 versionName，或删除错误 tag 后再发。"
  fi
  if git ls-remote --exit-code --tags origin "refs/tags/${TAG}" >/dev/null 2>&1; then
    die "远程已存在 tag $TAG。请先提升 versionName 再发新版本。"
  fi
  if gh release view "$TAG" >/dev/null 2>&1; then
    die "GitHub 上已存在 Release $TAG。请先提升 versionName 再发新版本。"
  fi
fi

echo "==> 准备发布 开疆 ${TAG}  (versionCode=${VERSION_CODE})"

if [[ "$SKIP_TESTS" -eq 0 ]]; then
  echo "==> 运行单元测试"
  ./gradlew testDebugUnitTest
else
  echo "==> 已跳过单元测试"
fi

echo "==> 本机编译正式签名 APK"
./gradlew assembleRelease
[[ -f "$RELEASE_APK" ]] || die "未找到构建产物 $RELEASE_APK"

APKSIGNER=""
if [[ -n "${ANDROID_HOME:-}" && -x "${ANDROID_HOME}/build-tools/34.0.0/apksigner" ]]; then
  APKSIGNER="${ANDROID_HOME}/build-tools/34.0.0/apksigner"
elif [[ -n "${ANDROID_SDK_ROOT:-}" && -x "${ANDROID_SDK_ROOT}/build-tools/34.0.0/apksigner" ]]; then
  APKSIGNER="${ANDROID_SDK_ROOT}/build-tools/34.0.0/apksigner"
elif [[ -f "$ROOT/local.properties" ]]; then
  SDK_DIR="$(sed -n 's/^sdk.dir=//p' "$ROOT/local.properties" | tail -n 1)"
  if [[ -n "$SDK_DIR" && -x "${SDK_DIR}/build-tools/34.0.0/apksigner" ]]; then
    APKSIGNER="${SDK_DIR}/build-tools/34.0.0/apksigner"
  fi
fi

if [[ -n "$APKSIGNER" ]]; then
  echo "==> 校验 APK 签名"
  "$APKSIGNER" verify --print-certs "$RELEASE_APK" >/dev/null \
    || die "APK 签名校验失败，拒绝发布未签名或签名异常的安装包"
else
  echo "==> 未找到 apksigner，跳过签名校验（请确认本机 Android SDK Build-Tools 34）"
fi

mkdir -p "$DIST_DIR"
cp "$RELEASE_APK" "$DIST_APK"
cp "$RELEASE_APK" "$ROOT/kaijiang.apk"
SHA256="$(shasum -a 256 "$DIST_APK" | awk '{print $1}')"
SIZE="$(wc -c < "$DIST_APK" | tr -d ' ')"

echo "==> 本地产物: $DIST_APK"
echo "    大小: ${SIZE} bytes"
echo "    SHA-256: ${SHA256}"

if [[ "$DRY_RUN" -eq 1 ]]; then
  echo "==> dry-run 完成：未打 tag、未推送、未创建 GitHub Release"
  exit 0
fi

if [[ -n "$NOTES_FILE" ]]; then
  [[ -f "$NOTES_FILE" ]] || die "找不到说明文件 $NOTES_FILE"
  NOTES="$(cat "$NOTES_FILE")"
fi

if [[ -z "$NOTES" ]]; then
  LAST_TAG="$(git describe --tags --abbrev=0 2>/dev/null || true)"
  if [[ -n "$LAST_TAG" ]]; then
    CHANGELOG="$(git log --pretty=format:'- %s' "${LAST_TAG}..HEAD")"
  else
    CHANGELOG="$(git log --pretty=format:'- %s' -20)"
  fi
  if [[ -z "$CHANGELOG" ]]; then
    CHANGELOG="- 本地构建并发布 ${TAG}"
  fi
  NOTES="$(cat <<EOF
### 开疆 (WalkOnline) ${TAG} 正式版

本安装包在本地用固定签名密钥构建后发布，可直接覆盖安装旧版并保留历史轨迹。

${CHANGELOG}

- 安装包：\`${APK_NAME}\`
- versionCode：\`${VERSION_CODE}\`
- SHA-256：\`${SHA256}\`

> 最低支持 Android 8.0（API 26），无需 Google Play 服务。请使用系统浏览器下载安装。
EOF
)"
fi

echo "==> 推送当前分支与 tag ${TAG}"
git push -u origin HEAD
git tag -a "$TAG" -m "开疆 ${TAG}"
git push origin "$TAG"

echo "==> 创建 GitHub Release 并上传本地 APK"
gh release create "$TAG" "$DIST_APK" \
  --title "开疆 ${TAG}" \
  --notes "$NOTES"

echo "==> 发布完成: $(gh release view "$TAG" --json url --jq .url)"
