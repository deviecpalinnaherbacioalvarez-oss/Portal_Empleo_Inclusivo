-- Permite eliminar cuentas de postulantes recién registradas y sin actividad ni revisión RRHH,
-- conservando intacta la protección sobre solicitudes CONADIS auditadas y cuentas con historial.
USE portal_empleo_inclusivo;

DROP TRIGGER IF EXISTS bd_conadis_auditada;
DROP PROCEDURE IF EXISTS sp_usuario_eliminar;

DELIMITER $$
CREATE TRIGGER bd_conadis_auditada BEFORE DELETE ON verificaciones_conadis FOR EACH ROW
BEGIN
    IF OLD.id_revisor IS NOT NULL
       OR OLD.estado <> 'PENDIENTE'
       OR EXISTS(
           SELECT 1
           FROM historial_verificaciones_conadis h
           WHERE h.id_verificacion = OLD.id_verificacion
             AND h.id_revisor IS NOT NULL
       ) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Las solicitudes CONADIS auditadas no se eliminan.';
    END IF;
END$$

CREATE PROCEDURE sp_usuario_eliminar(IN p_id INT)
BEGIN
    IF NOT EXISTS(SELECT 1 FROM usuarios WHERE id_usuario = p_id) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'La cuenta ya no existe.';
    END IF;

    IF EXISTS(SELECT 1 FROM verificaciones_conadis WHERE id_usuario = p_id AND estado = 'PENDIENTE' AND id_revisor IS NULL)
       AND NOT EXISTS(SELECT 1 FROM historial_verificaciones_conadis WHERE id_usuario = p_id AND id_revisor IS NOT NULL)
       AND NOT EXISTS(SELECT 1 FROM postulaciones WHERE id_usuario = p_id)
       AND NOT EXISTS(SELECT 1 FROM perfiles_postulantes WHERE id_usuario = p_id)
       AND NOT EXISTS(SELECT 1 FROM empresas WHERE id_usuario = p_id)
       AND NOT EXISTS(SELECT 1 FROM evaluaciones_rrhh WHERE id_evaluador = p_id)
       AND NOT EXISTS(SELECT 1 FROM auditoria_soporte WHERE id_usuario_afectado = p_id OR id_responsable = p_id)
       AND NOT EXISTS(SELECT 1 FROM incidencias_soporte WHERE id_responsable = p_id OR id_creador = p_id OR id_usuario_afectado = p_id) THEN
        DELETE FROM historial_verificaciones_conadis WHERE id_usuario = p_id;
        DELETE FROM verificaciones_conadis WHERE id_usuario = p_id;
    END IF;

    DELETE FROM usuarios WHERE id_usuario = p_id;
    IF ROW_COUNT() <> 1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'La cuenta ya no existe.';
    END IF;
END$$
DELIMITER ;
