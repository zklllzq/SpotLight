#!/bin/bash
# 生成 LightSpot release 签名 keystore
# 运行: ./scripts/generate-keystore.sh

set -e
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
KEYSTORE_PATH="$PROJECT_DIR/app/lightspot-release.keystore"
PROPS_PATH="$PROJECT_DIR/keystore.properties"

STORE_PASS="lightspot2025"
KEY_PASS="lightspot2025"
ALIAS="lightspot"

if [ -f "$KEYSTORE_PATH" ]; then
    echo "Keystore 已存在: $KEYSTORE_PATH"
    echo "如需重新生成，请先删除该文件"
    exit 0
fi

echo "正在生成 keystore..."
keytool -genkey -v \
    -keystore "$KEYSTORE_PATH" \
    -alias "$ALIAS" \
    -keyalg RSA \
    -keysize 2048 \
    -validity 10000 \
    -storepass "$STORE_PASS" \
    -keypass "$KEY_PASS" \
    -dname "CN=LightSpot, OU=Mobile, O=LightSpot, L=Beijing, S=Beijing, C=CN"

echo "正在创建 keystore.properties..."
cat > "$PROPS_PATH" << EOF
storePassword=$STORE_PASS
keyPassword=$KEY_PASS
keyAlias=$ALIAS
storeFile=app/lightspot-release.keystore
EOF

echo "完成！"
echo "  Keystore: $KEYSTORE_PATH"
echo "  配置: $PROPS_PATH"
echo ""
echo "请妥善保管 keystore 文件和密码，应用更新时必须使用同一 keystore。"
