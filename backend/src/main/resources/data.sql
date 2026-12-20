-- Seed against a joined target instead of a target-table subquery.
-- The non-administrator grants are one-time defaults; reboots must preserve admin changes.
INSERT INTO roles(code,name) SELECT 'CREATOR','创作者' FROM (SELECT 1 AS seed) s LEFT JOIN roles r ON r.code='CREATOR' WHERE r.id IS NULL;
INSERT INTO roles(code,name) SELECT 'REVIEWER','审核员' FROM (SELECT 1 AS seed) s LEFT JOIN roles r ON r.code='REVIEWER' WHERE r.id IS NULL;
INSERT INTO roles(code,name) SELECT 'ADMIN','管理员' FROM (SELECT 1 AS seed) s LEFT JOIN roles r ON r.code='ADMIN' WHERE r.id IS NULL;
INSERT INTO permissions(code,name) SELECT 'PROJECT_READ','读取自己的项目' FROM (SELECT 1 AS seed) s LEFT JOIN permissions p ON p.code='PROJECT_READ' WHERE p.id IS NULL;
INSERT INTO permissions(code,name) SELECT 'PROJECT_WRITE','编辑自己的项目' FROM (SELECT 1 AS seed) s LEFT JOIN permissions p ON p.code='PROJECT_WRITE' WHERE p.id IS NULL;
INSERT INTO permissions(code,name) SELECT 'RBAC_ADMIN','管理用户和角色' FROM (SELECT 1 AS seed) s LEFT JOIN permissions p ON p.code='RBAC_ADMIN' WHERE p.id IS NULL;
INSERT INTO permissions(code,name) SELECT 'ANIMATION_REVIEW','审核分配的动画' FROM (SELECT 1 AS seed) s LEFT JOIN permissions p ON p.code='ANIMATION_REVIEW' WHERE p.id IS NULL;
INSERT INTO role_permissions(role_id,permission_id) SELECT r.id,p.id FROM roles r CROSS JOIN permissions p LEFT JOIN role_permissions rp ON rp.role_id=r.id AND rp.permission_id=p.id LEFT JOIN app_seed s ON s.version='creator-default-v1' WHERE r.code='CREATOR' AND p.code IN ('PROJECT_READ','PROJECT_WRITE') AND s.version IS NULL AND rp.role_id IS NULL;
INSERT INTO app_seed(version) SELECT 'creator-default-v1' FROM (SELECT 1 AS seed) s LEFT JOIN app_seed t ON t.version='creator-default-v1' WHERE t.version IS NULL;
INSERT INTO role_permissions(role_id,permission_id) SELECT r.id,p.id FROM roles r CROSS JOIN permissions p LEFT JOIN role_permissions rp ON rp.role_id=r.id AND rp.permission_id=p.id WHERE r.code='ADMIN' AND p.code='RBAC_ADMIN' AND rp.role_id IS NULL;
INSERT INTO role_permissions(role_id,permission_id) SELECT r.id,p.id FROM roles r CROSS JOIN permissions p LEFT JOIN role_permissions rp ON rp.role_id=r.id AND rp.permission_id=p.id LEFT JOIN app_seed s ON s.version='reviewer-default-v1' WHERE r.code='REVIEWER' AND p.code='ANIMATION_REVIEW' AND s.version IS NULL AND rp.role_id IS NULL;
INSERT INTO app_seed(version) SELECT 'reviewer-default-v1' FROM (SELECT 1 AS seed) s LEFT JOIN app_seed t ON t.version='reviewer-default-v1' WHERE t.version IS NULL;

-- New installations and existing creators with write access get this grant once.
INSERT INTO permissions(code,name) SELECT 'PROJECT_DELETE','删除自己的项目和动画' FROM (SELECT 1 AS seed) s LEFT JOIN permissions p ON p.code='PROJECT_DELETE' WHERE p.id IS NULL;
INSERT INTO role_permissions(role_id,permission_id)
SELECT r.id,p.id FROM roles r
JOIN role_permissions w ON w.role_id=r.id
JOIN permissions oldp ON oldp.id=w.permission_id AND oldp.code='PROJECT_WRITE'
CROSS JOIN permissions p
LEFT JOIN role_permissions rp ON rp.role_id=r.id AND rp.permission_id=p.id
LEFT JOIN app_seed s ON s.version='creator-delete-v1'
WHERE r.code='CREATOR' AND p.code='PROJECT_DELETE' AND s.version IS NULL AND rp.role_id IS NULL;
INSERT INTO app_seed(version) SELECT 'creator-delete-v1' FROM (SELECT 1 AS seed) s LEFT JOIN app_seed t ON t.version='creator-delete-v1' WHERE t.version IS NULL;
