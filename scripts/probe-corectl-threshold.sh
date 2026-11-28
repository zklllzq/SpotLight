#!/system/bin/sh
# 摸 core_ctl 唤醒大核所需的线程数阈值，不依赖应用参与。
#
# 背景：PMA120/SM8850 的大核簇（cpu6/7）由 core_ctl 管理，busy_up_thres=60、min_cpus=0。
# 推测 decode 慢态的成因是 MNN 的 4 个线程占不满 6 个小核的 60% 忙碌率，大核因此不上线。
# 本探针用纯忙循环逐档加压，观察 active_cpus 何时从 0 变 2，给「加到几个线程」提供实测依据。
#
# 每档跑 8 秒，档间停 4 秒让 core_ctl 回落，全程约 1 分钟，温升可控。

CORECTL=/sys/devices/system/cpu/cpu6/core_ctl/active_cpus

spin_for() {
  n=$1
  dur=$2
  i=0
  while [ "$i" -lt "$n" ]; do
    ( end=$(($(date +%s) + dur)); while [ "$(date +%s)" -lt "$end" ]; do :; done ) &
    i=$((i + 1))
  done
}

report() {
  label=$1
  secs=$2
  i=0
  while [ "$i" -lt "$secs" ]; do
    big=$(cat $CORECTL 2>/dev/null)
    f0=$(cat /sys/devices/system/cpu/cpu0/cpufreq/scaling_cur_freq)
    f6=$(cat /sys/devices/system/cpu/cpu6/cpufreq/scaling_cur_freq)
    f7=$(cat /sys/devices/system/cpu/cpu7/cpufreq/scaling_cur_freq)
    echo "$label t=${i}s active_big=$big cpu0=$((f0 / 1000))MHz cpu6=$((f6 / 1000))MHz cpu7=$((f7 / 1000))MHz"
    i=$((i + 1))
    sleep 1
  done
}

echo "=== 基线（无负载）==="
report baseline 3

for n in 2 4 6 8; do
  echo "=== ${n} 线程忙循环 ==="
  spin_for "$n" 9
  sleep 1
  report "spin${n}" 7
  wait
  sleep 3
done

echo "=== 收尾（无负载）==="
report cooldown 3
echo PROBE_DONE
