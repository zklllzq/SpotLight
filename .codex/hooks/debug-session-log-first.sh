#!/bin/bash
# 旧入口。逻辑在用户目录的门禁脚本里，避免工作区根一切换就找不到文件。
exec /opt/homebrew/bin/python3 /Users/kevincheung/.cursor/hooks/lightspot-must-read-session-log.py
