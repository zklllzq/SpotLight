#!/system/bin/sh
# 采样目标进程各线程「最后运行在哪个 CPU 核」+ 各核实时频率，用于判定 decode 慢态是否为线程堆叠。
#
# 背景：PMA120/SM8850 上 decode 的 busy_ratio 会从 4.08 塌到 1.61，而 ThreadPool 派发计数显示
# 串行占比在快慢两态完全相同（60.5%~64.3%，noSlot/inactive 恒为 0），即退化不在派发层。
# busy_ratio≈2 且 8 核全部 online，指向内核把 4 个计算线程收拢到了 1~2 个核上
#（MNN worker 在 spin+yield，高温下 EAS 更倾向收拢任务、让其余核 idle 降温）。
#
# 输出为原始 /proc/<tid>/stat 行，字段解析放在 macOS 侧做（comm 含括号与空格，设备端 awk 不可靠）。
# 用法：sh sample-thread-cpu.sh <包名> <采样秒数>

PKG="${1:-com.xmankevin.lightspot.debug}"
DUR="${2:-420}"
OUT=/data/local/tmp/thrsample.txt

: > "$OUT"

# uptime 有 10ms 精度且单调；墙钟起点只记一次，macOS 侧据此把相对时间换算成 logcat 时间轴。
echo "WALLSTART $(date +%s) UPSTART $(cat /proc/uptime | cut -d' ' -f1)" >> "$OUT"

# 进程 PID 在循环内动态解析：整个采样窗口内应用可能尚未启动、也可能被杀后重启，
# 一次性取 PID 会让采样整段落空（实测出现过等待窗口内用户未打开应用而直接退出）。
END=$(($(date +%s) + DUR))
PID=""
# core_ctl 按小核簇忙碌率决定唤醒几个大核（busy_up_thres=60，min_cpus=0，max_cpus=2）。
# =C 记录大核簇当前活跃数：若慢态恒为 0、快态为 2，则「大核未被唤醒」即为慢态根因。
CORECTL=/sys/devices/system/cpu/cpu6/core_ctl/active_cpus

while [ "$(date +%s)" -lt "$END" ]; do
  if [ -z "$PID" ] || [ ! -d "/proc/$PID" ]; then
    PID=$(pidof "$PKG" 2>/dev/null | cut -d' ' -f1)
    if [ -z "$PID" ]; then
      sleep 0.5
      continue
    fi
    echo "PID $PID" >> "$OUT"
  fi
  echo "=T $(cut -d' ' -f1 /proc/uptime)" >> "$OUT"
  echo "=F $(cat /sys/devices/system/cpu/cpu[0-7]/cpufreq/scaling_cur_freq | tr '\n' ' ')" >> "$OUT"
  echo "=C $(cat $CORECTL 2>/dev/null)" >> "$OUT"
  cat /proc/"$PID"/task/*/stat >> "$OUT" 2>/dev/null
  sleep 0.25
done

echo "DONE" >> "$OUT"
