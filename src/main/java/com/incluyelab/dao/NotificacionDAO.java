package com.incluyelab.dao;

import com.incluyelab.model.Notificacion;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

/**
 * DAO para la entidad {@link Notificacion}.
 * Centraliza la creación, lectura y actualización de estado de lectura de notificaciones.
 */
public class NotificacionDAO extends BaseDAO<Notificacion> {

    // ==================== CREATE ====================

    /**
     * Registra una notificación dentro de una transacción abierta.
     */
    public void registrar(Connection cn, int idUsuario, String tipo, String titulo, String mensaje) throws SQLException {
        String sql = "INSERT INTO notificaciones(id_usuario, tipo, titulo, mensaje) VALUES(?, ?, ?, ?)";
        try (PreparedStatement ps = cn.prepareStatement(sql)) {
            asignarParametros(ps, idUsuario, tipo, titulo, mensaje);
            ps.executeUpdate();
        }
    }

    /**
     * Registra una notificación en su propia conexión.
     */
    public void guardar(Notificacion notificacion) throws SQLException {
        try (Connection cn = obtenerConexion()) {
            registrar(cn,
                    notificacion.getIdUsuario(),
                    notificacion.getTipo(),
                    notificacion.getTitulo(),
                    notificacion.getMensaje());
        }
    }

    // ==================== READ ====================

    public List<Notificacion> listarPorUsuario(int idUsuario) throws SQLException {
        String sql = "SELECT id_notificacion, id_usuario, tipo, titulo, mensaje, leida, fecha_creacion "
                + "FROM notificaciones "
                + "WHERE id_usuario = ? "
                + "ORDER BY id_notificacion DESC LIMIT 50";
        return consultarLista(sql, idUsuario);
    }

    public Notificacion buscarPorId(int idNotificacion) throws SQLException {
        String sql = "SELECT id_notificacion, id_usuario, tipo, titulo, mensaje, leida, fecha_creacion "
                + "FROM notificaciones WHERE id_notificacion = ?";
        return consultarUno(sql, idNotificacion);
    }

    // ==================== UPDATE ====================

    public boolean marcarLeida(int idUsuario, int idNotificacion) throws SQLException {
        String sql = idNotificacion == 0
                ? "UPDATE notificaciones SET leida = 1 WHERE id_usuario = ? AND leida = 0"
                : "UPDATE notificaciones SET leida = 1 WHERE id_usuario = ? AND id_notificacion = ?";
        try (Connection cn = obtenerConexion();
             PreparedStatement ps = cn.prepareStatement(sql)) {
            ps.setInt(1, idUsuario);
            if (idNotificacion > 0) {
                ps.setInt(2, idNotificacion);
            }
            return ps.executeUpdate() > 0;
        }
    }

    // ==================== MAPPER ====================

    @Override
    protected Notificacion mapear(ResultSet rs) throws SQLException {
        Notificacion n = new Notificacion();
        n.setIdNotificacion(rs.getInt("id_notificacion"));
        n.setIdUsuario(rs.getInt("id_usuario"));
        n.setTipo(rs.getString("tipo"));
        n.setTitulo(rs.getString("titulo"));
        n.setMensaje(rs.getString("mensaje"));
        n.setLeida(rs.getBoolean("leida"));
        n.setFechaCreacion(fechaHora(rs, "fecha_creacion"));
        return n;
    }
}
