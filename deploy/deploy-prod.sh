#!/usr/bin/env bash
# PMS 生产环境一键部署（在 10.1.3.32 上执行）
# ⚠️ 本脚本设计上不包含任何 mysql/redis 操作；只动 代码/构建产物/进程
set -euo pipefail
RDPMS=/home/ai/projects/rdpms
BRANCH=codex/pms-upgrade-prod-20260808
MVN=""
for c in /opt/apache-maven-*/bin/mvn /home/ai/apache-maven-*/bin/mvn; do
  [ -x "$c" ] && MVN="$c" && break
done
[ -n "$MVN" ] || { echo "!! 未找到 maven"; exit 1; }
echo "使用 maven: $MVN"

echo "=============================================="
echo "  即将部署到【生产环境 10.1.3.32】"
echo "  本操作不动数据库，只更新代码并重启服务"
echo "=============================================="
# 支持 DEPLOY_CONFIRM=yes 跳过交互(自动化/SSH 非交互场景); 人工执行仍需输入 yes
if [ "${DEPLOY_CONFIRM:-}" != "yes" ]; then
  read -r -p "确认请输入 yes: " CONFIRM
  [ "$CONFIRM" = "yes" ] || { echo "已取消"; exit 1; }
fi

cd "$RDPMS"
echo "[1/6] 工作区检查"
git diff-index --quiet HEAD -- || { echo "!! 有未提交修改，请先处理"; exit 1; }

echo "[2/6] 拉取代码 $BRANCH"
git pull origin "$BRANCH"

echo "[3/6] 构建后端"
cd "$RDPMS/yudao-source"
"$MVN" -pl yudao-server -am package -DskipTests -q

echo "[4/6] 备份并替换 jar"
TS=$(date +%Y%m%d_%H%M%S)
cp "$RDPMS/yudao-server.jar" "$RDPMS/yudao-server.jar.bak.$TS"
cp yudao-server/target/yudao-server.jar "$RDPMS/yudao-server.jar"

echo "[5/6] 重启后端"
PID=$(ss -tlnp 2>/dev/null | grep ':48080' | grep -oP 'pid=\K[0-9]+' | head -1 || true)
if [ -n "$PID" ]; then kill "$PID" || true; fi
# 等待端口真正释放再启动(旧进程 shutdown hook 最长约 30-60s;固定 sleep 4 会竞态)
PORT_WAIT=0
while ss -tln 2>/dev/null | grep -q ':48080 '; do
  PORT_WAIT=$((PORT_WAIT+2))
  [ $PORT_WAIT -ge 90 ] && { echo "!! 端口 48080 释放超时(90s),强制 kill -9"; ss -tlnp 2>/dev/null | grep ':48080' | grep -oP 'pid=\K[0-9]+' | xargs -r kill -9; sleep 2; break; }
  sleep 2
done
echo "端口已释放(等待 ${PORT_WAIT}s),启动新进程..."
cd "$RDPMS"
setsid java -Duser.timezone=Asia/Shanghai -jar yudao-server.jar --spring.profiles.active=local > /tmp/yudao-server.log 2>&1 < /dev/null &

echo "[6/6] 等待就绪"
for i in $(seq 1 30); do sleep 2; ss -tln | grep -q ':48080' && break; done
ss -tln | grep -q ':48080' || { echo "!! 后端未就绪！立即回滚: bash deploy/rollback-prod.sh"; exit 1; }
echo "OK 部署完成 commit=$(git rev-parse --short HEAD)"
echo "$(date '+%F %T') deploy-prod $(git rev-parse --short HEAD) by $(whoami)" >> "$RDPMS/releases.log"
echo "前端由 Vite dev 自动热更。请立即抽查生产关键功能！"
