#!/bin/sh
# 用本地 Paper 基线复原编译依赖。可用第一个参数指定另一份相同基线。
set -eu
cd "$(dirname "$0")"
base=${1:-../../临时/测试服/Networks方案评估-20261122.6r0o9dzc/srv}
mkdir -p libs
copy_library() {
    path=$1
    cp "$base/libraries/$path" libs/
}
frozen=${COREAGES_FIELD_BUNDLE:-../../备份/20261201-银河力场碎片与鞘翅候选}
cp "${2:-$frozen/Slimefun.jar}" libs/Slimefun-field.jar
cp "${3:-$frozen/Galactifun.jar}" libs/Galactifun-field.jar
dreambind=${4:-../../临时/测试服/远古碎片-20261129/srv/plugins/DreamBind-1.8.4-SNAPSHOT.jar}
cp "$dreambind" libs/DreamBind-1.8.4-SNAPSHOT.jar
copy_library io/papermc/paper/paper-api/26.3.build.245-stable/paper-api-26.3.build.245-stable.jar
copy_library net/kyori/adventure-api/5.2.0/adventure-api-5.2.0.jar
copy_library net/kyori/adventure-key/5.2.0/adventure-key-5.2.0.jar
copy_library com/google/guava/guava/33.6.0-jre/guava-33.6.0-jre.jar
copy_library net/md-5/bungeecord-chat/1.21-R0.2-deprecated+build.21/bungeecord-chat-1.21-R0.2-deprecated+build.21.jar
copy_library org/jspecify/jspecify/1.0.0/jspecify-1.0.0.jar
shasum -a 256 -c libs.sha256
