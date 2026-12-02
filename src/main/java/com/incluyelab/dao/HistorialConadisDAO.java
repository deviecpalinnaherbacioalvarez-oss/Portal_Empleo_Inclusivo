package com.incluyelab.dao;

import com.incluyelab.model.HistorialVerificacionConadis;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.List;

/**
 * DAO para la entidad {@link HistorialVerificacionConadis}.
 * Gestiona la trazabilidad de eventos sobre las solicitudes de verificación CONADIS.
 */
public class HistorialConadisDAO extends BaseDAO<HistorialVerificacionConadis> {

    // ==================== CREATE ====================

    public void registrar(
            Connection cn,
            int idVerificacion,
            String estado,
            String motivo,
            Integer idRevisor,
            String accion) throws SQLException {
        String sql = "INSERT INTO historial_verificaciones_conadis"
                + "(id_verificacion, id_usuario, rui, carnet_archivo, estado, motivo, id_revisor, accion, fecha_evento) "
                + "SELECT id_verificacion, id_usuario, rui, carnet_archivo, ?, ?, ?, ?, NOW() "
                + "FROM verificaciones_conadis WHERE id_verificacion = ?";
        try (PreparedStatement ps = cn.prepareStatement(sql)) {
            ps.setString(1, estado);
            ps.setString(2, motivo == null ? "" : motivo);
            if (idRevisor == null) {
                ps.setNull(3, Types.INTEGER);
            } else {
                ps.setInt(3, idRevisor);
            }
            ps.setString(4, accion);
            ps.setInt(5, idVerificacion);
            ps.executeUpdate();
        }
    }

    // ==================== READ ====================

    public List<HistorialVerificacionConadis> listarPorVerificacion(int idVerificacion) throws SQLException {
        String sql = "SELECT h.id_historial, h.id_verificacion, h.estado, h.motivo, h.accion, "
                + "h.fecha_evento, r.nombre AS nombre_revisor "
                + "FROM historial_verificaciones_conadis h "
                + "LEFT JOIN usuarios r ON r.id_usuario = h.id_revisor "
                + "WHERE h.id_verificacion = ? "
                + "ORDER BY h.id_historial DESC";
        return consultarLista(sql, idVerificacion);
    }

    // ==================== MAPPER ====================

    @Override
    protected HistorialVerificacionConadis mapear(ResultSet rs) throws SQLException {
        HistorialVerificacionConadis h = new HistorialVerificacionConadis();
        h.setIdHistorial(rs.getInt("id_historial"));
        h.setIdVerificacion(rs.getInt("id_verificacion"));
        h.setEstado(rs.getString("estado"));
        h.setMotivo(rs.getString("motivo"));
        h.setAccion(rs.getString("accion"));
        h.setNombreRevisor(rs.getString("nombre_revisor"));
        h.setFechaEvento(rs.getObject("fecha_evento", LocalDateTime.class));
        return h;
    }
}
