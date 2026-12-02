-- 迭代17.1：OA 需求跟踪独立页面菜单（测试库执行；生产发布时在生产库执行同样内容）
-- 菜单（type=2，挂在「项目管理总览」7000 下）
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, keep_alive, always_show, creator, updater, deleted)
VALUES (7321, 'OA需求跟踪', '', 2, 17, 7000, 'demand-track', 'ep:document', 'pms/demand-track/index', 'PmsDemandTrack', 0, b'1', b'1', b'1', '1', '1', b'0');

-- 按钮权限：查询
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, keep_alive, always_show, creator, updater, deleted)
VALUES (7322, 'OA需求查询', 'pms:demand-track:query', 3, 1, 7321, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '1', b'0');

-- 角色绑定（与超期提醒同款 9 角色）
INSERT INTO system_role_menu (role_id, menu_id, creator, updater, deleted, tenant_id) VALUES
(1, 7321, '1', '1', b'0', 1),
(2, 7321, '1', '1', b'0', 1),
(160, 7321, '1', '1', b'0', 1),
(161, 7321, '1', '1', b'0', 1),
(162, 7321, '1', '1', b'0', 1),
(163, 7321, '1', '1', b'0', 1),
(164, 7321, '1', '1', b'0', 1),
(167, 7321, '1', '1', b'0', 1),
(8800000000000000009, 7321, '1', '1', b'0', 1),
(1, 7322, '1', '1', b'0', 1),
(2, 7322, '1', '1', b'0', 1),
(160, 7322, '1', '1', b'0', 1),
(161, 7322, '1', '1', b'0', 1),
(162, 7322, '1', '1', b'0', 1),
(163, 7322, '1', '1', b'0', 1),
(164, 7322, '1', '1', b'0', 1),
(167, 7322, '1', '1', b'0', 1),
(8800000000000000009, 7322, '1', '1', b'0', 1);
