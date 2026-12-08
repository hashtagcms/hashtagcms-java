-- The admin's Download button needs the `download` permission (it used to need `read`).
-- An installed site gets the permission here, given to every role that already has `read`, so nothing changes for
-- anyone. A fresh install has no permissions yet when this runs; the seed (db/seed/permissions.json) adds `download`.

INSERT INTO permissions (id, name, label, created_at, updated_at)
SELECT (SELECT MAX(id) FROM permissions) + 1, 'download', 'Download Access', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE EXISTS (SELECT 1 FROM permissions) AND NOT EXISTS (SELECT 1 FROM permissions WHERE name = 'download');

INSERT INTO permission_role (permission_id, role_id)
SELECT d.id, pr.role_id
FROM permission_role pr
JOIN permissions r ON r.id = pr.permission_id AND r.name = 'read'
JOIN permissions d ON d.name = 'download'
WHERE NOT EXISTS (SELECT 1 FROM permission_role x WHERE x.permission_id = d.id AND x.role_id = pr.role_id);

-- The id above was given explicitly: move the id sequence past it.
SELECT setval(pg_get_serial_sequence('permissions', 'id'), (SELECT MAX(id) FROM permissions))
WHERE EXISTS (SELECT 1 FROM permissions);
