package com.incluyelab.dao;

import com.incluyelab.model.PerfilPostulante.Experiencia;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

/**
 * DAO para la entidad {@link Experiencia} (tabla {@code experiencias_postulante}).
 */
public class ExperienciaPostulanteDAO extends BaseDAO<Experiencia> {

    // ==================== CREATE ====================

    public void guardar(int idUsuario, Experiencia experiencia) throws SQLException {
        validar(experiencia);
        String sql = "INSERT INTO experiencias_postulante"
                + "(id_usuario, cargo, organizacion, fecha_inicio, fecha_fin, descripcion) "
                + "VALUES(?, ?, ?, ?, ?, ?)";
        try (Connection cn = obtenerConexion();
             PreparedStatement ps = cn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            asignarParametros(ps, idUsuario, experiencia.getCargo(), experiencia.getOrganizacion(),
                    experiencia.getInicio(), experiencia.getFin(), experiencia.getDescripcion());
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) {
                    experiencia.setId(rs.getInt(1));
                }
            }
        }
    }

    // ==================== READ ====================

    public List<Experiencia> listarPorUsuario(int idUsuario) throws SQLException {
        String sql = "SELECT id_experiencia, cargo, organizacion, fecha_inicio, fecha_fin, descripcion "
                + "FROM experiencias_postulante WHERE id_usuario = ? ORDER BY id_experiencia DESC";
        return consultarLista(sql, idUsuario);
    }

    public Experiencia buscarPorId(int idExperiencia, int idUsuario) throws SQLException {
        String sql = "SELECT id_experiencia, cargo, organizacion, fecha_inicio, fecha_fin, descripcion "
                + "FROM experiencias_postulante WHERE id_experiencia = ? AND id_usuario = ?";
        return consultarUno(sql, idExperiencia, idUsuario);
    }

    // ==================== UPDATE ====================

    public boolean actualizar(int idUsuario, Experiencia experiencia) throws SQLException {
        if (experiencia == null || experiencia.getId() < 1) {
            throw new IllegalArgumentException("Elemento no válido.");
        }
        validar(experiencia);
        String sql = "UPDATE experiencias_postulante "
                + "SET cargo = ?, organizacion = ?, fecha_inicio = ?, fecha_fin = ?, descripcion = ? "
                + "WHERE id_experiencia = ? AND id_usuario = ?";
        try (Connection cn = obtenerConexion();
             PreparedStatement ps = cn.prepareStatement(sql)) {
            asignarParametros(ps, experiencia.getCargo(), experiencia.getOrganizacion(),
                    experiencia.getInicio(), experiencia.getFin(), experiencia.getDescripcion(),
                    experiencia.getId(), idUsuario);
            if (ps.executeUpdate() != 1) {
                throw new IllegalArgumentException("El elemento no existe o no pertenece a tu perfil.");
            }
            return true;
        }
    }

    // ==================== DELETE ====================

    public boolean eliminar(int idExperiencia, int idUsuario) throws SQLException {
        String sql = "DELETE FROM experiencias_postulante WHERE id_experiencia = ? AND id_usuario = ?";
        try (Connection cn = obtenerConexion();
             PreparedStatement ps = cn.prepareStatement(sql)) {
            asignarParametros(ps, idExperiencia, idUsuario);
            if (ps.executeUpdate() != 1) {
                throw new IllegalArgumentException("Elemento no encontrado.");
            }
            return true;
        }
    }

    // ==================== MAPPER ====================

    @Override
    protected Experiencia mapear(ResultSet rs) throws SQLException {
        Experiencia e = new Experiencia();
        e.setId(rs.getInt("id_experiencia"));
        e.setCargo(rs.getString("cargo"));
        e.setOrganizacion(rs.getString("organizacion"));
        e.setInicio(rs.getString("fecha_inicio"));
        e.setFin(rs.getString("fecha_fin"));
        e.setDescripcion(rs.getString("descripcion"));
        return e;
    }

    private void validar(Experiencia e) {
        if (e == null) {
            throw new IllegalArgumentException("Completa los datos de experiencia.");
        }
        validarTexto(e.getCargo(), 150, "cargo");
        validarTexto(e.getOrganizacion(), 150, "organizacion");
        validarTexto(e.getInicio(), 30, "inicio");
        validarTexto(e.getFin(), 30, "fin");
        validarTexto(e.getDescripcion(), 2000, "descripcion");
    }

    private void validarTexto(String valor, int max, String campo) {
        if (valor == null || valor.trim().isEmpty() || valor.length() > max) {
            throw new IllegalArgumentException("Revisa el campo " + campo + ".");
        }
    }
}
