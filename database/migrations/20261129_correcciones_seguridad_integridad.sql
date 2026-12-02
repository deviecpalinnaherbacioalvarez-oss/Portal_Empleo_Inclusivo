-- Migracion idempotente (2026-11-29):
-- 1) Migra cualquier credencial demo heredada en texto plano a hash PBKDF2-HMAC-SHA256 (600000 iteraciones).
-- 2) Agrega restriccion UNIQUE(id_usuario, id_oferta) en postulaciones para evitar duplicados por concurrencia.
-- No elimina registros existentes.
USE portal_empleo_inclusivo;

-- 1) Hashes PBKDF2 para cuentas semilla que aun estuvieran en texto plano (y clave fuerte para ADMIN).
UPDATE usuarios SET contrasena = 'pbkdf2$600000$IwZBErhX0kAKCy7LdkBV2A==$HCvHUmFfqBBRjbAiLtvExVNXbF5ocyVs1bXb2qU3FII='
WHERE correo = 'admin@incluyelab.pe'
  AND contrasena IN ('123456', 'pbkdf2$600000$2CH8nIfc/yqP+TPqd9+GoA==$OliYbqbcbro88wxaRfuVfFqF/XwSPODrm7xBQ2KJcnE=');
UPDATE usuarios SET contrasena = 'pbkdf2$600000$Tspz0sAvmTpVb42Nw1G/3A==$3UYhUqsqgEcMjzgzuFQ3kmWwWtoxMGPjl3DWFXLaLQ0='
WHERE correo = 'empresa@incluyelab.pe' AND contrasena = 'Empresa#2026';
UPDATE usuarios SET contrasena = 'pbkdf2$600000$LF7QAuI/G8bzb/wzRwp5GQ==$8r8TXXMdU5RhQnIb8pv0vQcSh5D1jiyU6Jq67/imdpY='
WHERE correo = 'sofia@correo.com' AND contrasena = '123456';
UPDATE usuarios SET contrasena = 'pbkdf2$600000$tvVso/TgcAPdQSrzgIP+IA==$lLAJTbZ1rPg9wwJQIyVUYk3opNdaltMKIhAzC6hHov4='
WHERE correo = 'luis@correo.com' AND contrasena = '123456';
UPDATE usuarios SET contrasena = 'pbkdf2$600000$iykm0SperUnojw0Bb41s5Q==$mwj7n0KdxT1VD4eKbI1BXdytfawUzkm+9s3qwU7pQ88='
WHERE correo = 'talento@bcp.com.pe' AND contrasena = 'Empresa#2026';
UPDATE usuarios SET contrasena = 'pbkdf2$600000$koqscHv6dRkb6kv62WHimw==$g0KdR3S81Sp/Qa33A4aWZPXxfhK4RF+r1kQoUb2CVfk='
WHERE correo = 'empleos@interbank.pe' AND contrasena = 'Empresa#2026';
UPDATE usuarios SET contrasena = 'pbkdf2$600000$fr0IERvBvAMF9oBPhROCGA==$bnmWDzu3CU3Bst4EAlGD4lOzPSrvThDms0Bed+Dal8o='
WHERE correo = 'personas@alicorp.com.pe' AND contrasena = 'Empresa#2026';
UPDATE usuarios SET contrasena = 'pbkdf2$600000$LL4u/ASmDThktht39xC/Kw==$li+li+bv1qcwG/s36T2Wd4vlRwI6HGdh8jWM3/AVzP8='
WHERE correo = 'inclusion@rimac.com' AND contrasena = 'Empresa#2026';
UPDATE usuarios SET contrasena = 'pbkdf2$600000$+3tNEFXqHyNunQkZbgph1w==$IaOkajBx2fAmxEwr7kFSl+oaYc+N3K+ihjgkwrVM6uQ='
WHERE correo = 'talento@entel.pe' AND contrasena = 'Empresa#2026';
UPDATE usuarios SET contrasena = 'pbkdf2$600000$YY2n8EuhFGYZfblEdpMkQQ==$ogN5r4X68sZzNWOPD6vGpsn6vYrfQHC5kCfnwTUQYSk='
WHERE correo = 'empleos@sodimac.com.pe' AND contrasena = 'Empresa#2026';
UPDATE usuarios SET contrasena = 'pbkdf2$600000$8B7IQyEyTDLmKiNv0ev1hA==$BYR7sTmY7OXcRs/Lx1YofFYELHMKvsrW9zgOCT3MsEU='
WHERE correo = 'trabaja@inkafarma.pe' AND contrasena = 'Empresa#2026';
UPDATE usuarios SET contrasena = 'pbkdf2$600000$549MUl5NyviNeX+do7ZkGw==$ZWkEFP9XumOumH6sBfkGAtM7glaGq//eD+YcBobgEhs='
WHERE correo = 'talento@yape.com.pe' AND contrasena = 'Empresa#2026';

-- 2) Indice unico para impedir postulaciones duplicadas ante doble clic o concurrencia.
SET @dups_postulaciones = (
    SELECT COUNT(*)
    FROM (
        SELECT id_usuario, id_oferta
        FROM postulaciones
        GROUP BY id_usuario, id_oferta
        HAVING COUNT(*) > 1
    ) d
);
SET @ddl = IF(
    (SELECT COUNT(*) FROM information_schema.statistics
     WHERE table_schema = DATABASE()
       AND table_name = 'postulaciones'
       AND index_name = 'uq_postulacion_usuario_oferta') = 0
    AND @dups_postulaciones = 0,
    'ALTER TABLE postulaciones ADD UNIQUE KEY uq_postulacion_usuario_oferta(id_usuario, id_oferta)',
    'SELECT 1'
);
PREPARE stmt_post FROM @ddl;
EXECUTE stmt_post;
DEALLOCATE PREPARE stmt_post;

-- Verificacion (solo lectura).
SELECT COUNT(*) AS usuarios_sin_pbkdf2 FROM usuarios WHERE contrasena NOT LIKE 'pbkdf2$%';
SHOW INDEX FROM postulaciones WHERE Key_name = 'uq_postulacion_usuario_oferta';
