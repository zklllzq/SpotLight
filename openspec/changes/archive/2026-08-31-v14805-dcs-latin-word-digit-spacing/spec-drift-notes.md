# Spec Drift Notes

格式：`kind: ADDED|MODIFIED|REMOVED|RENAMED | capability | 一句话`

- kind: MODIFIED | display-copy-system | 升级策略由「按篇 lazy、禁冷启动全库扫」改为「覆盖安装窗内全量重写再进首页；新安装不扫；冷启动只读已落盘」
- kind: ADDED | display-copy-system | Feed 展示副本、四窗口、固定字面量写死、写盘失败下次当未命中
- kind: MODIFIED | data-cleanup-feed-cache | 清资讯缓存须同时删文章+Feed 展示副本；确认文案不改
- kind: ADDED | unified-dialog-scroll-fade | 进度弹窗必须走 UnifiedDialog 壳与统一宽度
- kind: ADDED | display-copy-system | 列表热路径可经进程内表 + `_list_titles.json` 一次灌表；单条 sidecar 仍是指纹/写盘准绳；业务禁止 getAll
- kind: ADDED | display-copy-system | 标题表须合并不得整表替换；禁止滑动冻结整张标题表 | source: Phase5/6 真机 + 用户否决
