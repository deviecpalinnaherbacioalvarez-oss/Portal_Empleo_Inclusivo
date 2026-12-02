package com.incluyelab.dao;

import com.incluyelab.model.PerfilPostulante.Certificacion;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

/**
 * DAO para la entidad {@link Certificacion} (tabla {@code certificaciones_postulante}).
 */
public class CertificacionPostulanteDAO extends BaseDAO<Certificacion> {

    // ==================== CREATE ====================

    public void guardar(int idUsuario, Certificacion certificacion) throws SQLException {
        validar(certificacion);
        String sql = "INSERT INTO certificaciones_postulante"
                + "(id_usuario, nombre, emisor, fecha_emision, credencial_url) "
                + "VALUES(?, ?, ?, ?, ?)";
        try (Connection cn = obtenerConexion();
             PreparedStatement ps = cn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            asignarParametros(ps, idUsuario, certificacion.getNombre(), certificacion.getEmisor(),
                    certificacion.getFecha(), certificacion.getUrl());
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) {
                    certificacion.setId(rs.getInt(1));
                }
            }
        }
    }

    // ==================== READ ====================

    public List<Certificacion> listarPorUsuario(int idUsuario) throws SQLException {
        String sql = "SELECT id_certificacion, nombre, emisor, fecha_emision, credencial_url "
                + "FROM certificaciones_postulante WHERE id_usuario = ? ORDER BY id_certificacion DESC";
        return consultarLista(sql, idUsuario);
    }

    public Certificacion buscarPorId(int idCertificacion, int idUsuario) throws SQLException {
        String sql = "SELECT id_certificacion, nombre, emisor, fecha_emision, credencial_url "
                + "FROM certificaciones_postulante WHERE id_certificacion = ? AND id_usuario = ?";
        return consultarUno(sql, idCertificacion, idUsuario);
    }

    // ==================== UPDATE ====================

    public boolean actualizar(int idUsuario, Certificacion certificacion) throws SQLException {
        if (certificacion == null || certificacion.getId() < 1) {
            throw new IllegalArgumentException("Elemento no válido.");
        }
        validar(certificacion);
        String sql = "UPDATE certificaciones_postulante "
                + "SET nombre = ?, emisor = ?, fecha_emision = ?, credencial_url = ? "
                + "WHERE id_certificacion = ? AND id_usuario = ?";
        try (Connection cn = obtenerConexion();
             PreparedStatement ps = cn.prepareStatement(sql)) {
            asignarParametros(ps, certificacion.getNombre(), certificacion.getEmisor(),
                    certificacion.getFecha(), certificacion.getUrl(),
                    certificacion.getId(), idUsuario);
            if (ps.executeUpdate() != 1) {
                throw new IllegalArgumentException("El elemento no existe o no pertenece a tu perfil.");
            }
            return true;
        }
    }

    // ==================== DELETE ====================

    public boolean eliminar(int idCertificacion, int idUsuario) throws SQLException {
        String sql = "DELETE FROM certificaciones_postulante WHERE id_certificacion = ? AND id_usuario = ?";
        try (Connection cn = obtenerConexion();
             PreparedStatement ps = cn.prepareStatement(sql)) {
            asignarParametros(ps, idCertificacion, idUsuario);
            if (ps.executeUpdate() != 1) {
                throw new IllegalArgumentException("Elemento no encontrado.");
            }
            return true;
        }
    }

    // ==================== MAPPER ====================

    @Override
    protected Certificacion mapear(ResultSet rs) throws SQLException {
        Certificacion c = new Certificacion();
        c.setId(rs.getInt("id_certificacion"));
        c.setNombre(rs.getString("nombre"));
        c.setEmisor(rs.getString("emisor"));
        c.setFecha(rs.getString("fecha_emision"));
        c.setUrl(rs.getString("credencial_url"));
        return c;
    }

    private void validar(Certificacion c) {
        if (c == null) {
            throw new IllegalArgumentException("Completa los datos de certificación.");
        }
        validarTexto(c.getNombre(), 200, "certificacion");
        validarTexto(c.getEmisor(), 150, "emisor");
        validarTexto(c.getFecha(), 30, "fecha");
        String url = c.getUrl();
        if (url != null && url.length() > 500) {
            throw new IllegalArgumentException("Revisa el campo enlace.");
        }
        if (url != null && !url.isEmpty() && !url.matches("https?://.+")) {
            throw new IllegalArgumentException("El enlace de la credencial debe empezar con http:// o https://.");
        }
    }

    private void validarTexto(String valor, int max, String campo) {
        if (valor == null || valor.trim().isEmpty() || valor.length() > max) {
            throw new IllegalArgumentException("Revisa el campo " + campo + ".");
        }
    }
}
