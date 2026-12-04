INSERT INTO roles(code,name) SELECT 'CREATOR','创作者' WHERE NOT EXISTS (SELECT 1 FROM roles WHERE code='CREATOR');
INSERT INTO roles(code,name) SELECT 'REVIEWER','审核员' WHERE NOT EXISTS (SELECT 1 FROM roles WHERE code='REVIEWER');
INSERT INTO roles(code,name) SELECT 'ADMIN','管理员' WHERE NOT EXISTS (SELECT 1 FROM roles WHERE code='ADMIN');
INSERT INTO permissions(code,name) SELECT 'PROJECT_READ','读取自己的项目' WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code='PROJECT_READ');
INSERT INTO permissions(code,name) SELECT 'PROJECT_WRITE','编辑自己的项目' WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code='PROJECT_WRITE');
INSERT INTO role_permissions(role_id,permission_id) SELECT r.id,p.id FROM roles r CROSS JOIN permissions p WHERE r.code='CREATOR' AND p.code IN ('PROJECT_READ','PROJECT_WRITE') AND NOT EXISTS (SELECT 1 FROM role_permissions rp WHERE rp.role_id=r.id AND rp.permission_id=p.id);
