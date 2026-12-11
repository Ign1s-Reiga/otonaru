#!/bin/sh
# gradle.properties の SemVer を MARKETING_VERSION / ビルド番号に流し込んで Xcode プロジェクトを生成する
set -eu
cd "$(dirname "$0")"
OTONARU_VERSION=$(sed -n 's/^otonaru.version=//p' ../gradle.properties)
OTONARU_BUILD=$(echo "${OTONARU_VERSION%%-*}" | awk -F. '{ print $1 * 10000 + $2 * 100 + $3 }')
export OTONARU_VERSION OTONARU_BUILD
xcodegen generate
