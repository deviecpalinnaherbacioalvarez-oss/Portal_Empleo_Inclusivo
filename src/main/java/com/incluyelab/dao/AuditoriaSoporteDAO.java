package com.incluyelab.dao;

import com.incluyelab.model.AccionSoporte;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

/**
 * DAO para la entidad {@link AccionSoporte} (tabla {@code auditoria_soporte}).
 * Registra y consulta la auditoría de acciones críticas ejecutadas por Soporte Técnico.
 */
public class AuditoriaSoporteDAO extends BaseDAO<AccionSoporte> {

    // ==================== CREATE ====================

    public void registrar(
            Connection cn,
            int idIncidencia,
            int idAfectado,
            int idActor,
            String accion,
            String motivo,
            String resultado,
            String metodo) throws SQLException {
        String sql = "INSERT INTO auditoria_soporte"
                + "(id_incidencia, id_usuario_afectado, id_responsable, accion, motivo, resultado, metodo_verificacion) "
                + "VALUES(?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = cn.prepareStatement(sql)) {
            asignarParametros(ps, idIncidencia, idAfectado, idActor, accion, motivo, resultado, metodo);
            ps.executeUpdate();
        }
    }

    // ==================== READ ====================

    public boolean existeAccionExitosa(Connection cn, int idIncidencia, String accion) throws SQLException {
        String sql = "SELECT 1 FROM auditoria_soporte "
                + "WHERE id_incidencia = ? AND accion = ? AND resultado = 'EXITO' LIMIT 1";
        return existe(cn, sql, idIncidencia, accion);
    }

    public List<AccionSoporte> listarPorResponsable(int idActor) throws SQLException {
        String sql = "SELECT a.id_auditoria, i.numero_ticket, u.nombre AS afectado, "
                + "s.nombre AS responsable, a.accion, a.motivo, a.resultado, "
                + "a.metodo_verificacion, a.fecha_accion "
                + "FROM auditoria_soporte a "
                + "JOIN incidencias_soporte i ON i.id_incidencia = a.id_incidencia "
                + "JOIN usuarios u ON u.id_usuario = a.id_usuario_afectado "
                + "JOIN usuarios s ON s.id_usuario = a.id_responsable "
                + "WHERE a.id_responsable = ? "
                + "AND EXISTS (SELECT 1 FROM usuarios acc WHERE acc.id_usuario = ? AND acc.rol = 'SOPORTE_TECNICO' AND acc.estado = 'activo') "
                + "ORDER BY a.id_auditoria DESC LIMIT 100";
        return consultarLista(sql, idActor, idActor);
    }

    // ==================== MAPPER ====================

    @Override
    protected AccionSoporte mapear(ResultSet rs) throws SQLException {
        AccionSoporte a = new AccionSoporte();
        a.setIdAuditoria(rs.getInt("id_auditoria"));
        a.setNumeroTicket(rs.getString("numero_ticket"));
        a.setUsuarioAfectado(rs.getString("afectado"));
        a.setResponsable(rs.getString("responsable"));
        a.setAccion(rs.getString("accion"));
        a.setMotivo(rs.getString("motivo"));
        a.setResultado(rs.getString("resultado"));
        a.setMetodoVerificacion(rs.getString("metodo_verificacion"));
        a.setFechaAccion(fechaHora(rs, "fecha_accion"));
        return a;
    }
}
