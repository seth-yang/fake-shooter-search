insert or ignore into sys_config (id, value, readonly, remark) values
('system.version', '1.0.0', 1, '系统版本号'),
('scanner.task.cron', '0 3 * * * ?', 0, '自动扫描任务 cron 表达式'),
('assrt.token', '', 0, 'ASSRT API Token')
;

-- 默认管理员 admin / admin123（PBKDF2WithHmacSHA256, 120000 次迭代）
insert or ignore into sys_user (id, username, password_hash, display_name, admin, enabled, created_at, last_login_at) values
('00000000-0000-0000-0000-000000000001', 'admin', '120000:c3VidGl0bGUtZmluZGVyLWFkbWlu:BdsULdeAgzIReN8D0mkfoL6kl/kG8qcWjUPMsmlUXGM=', 'Administrator', 1, 1, '2026-01-01 00:00:00', null)
;
