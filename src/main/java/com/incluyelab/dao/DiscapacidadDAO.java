package com.incluyelab.dao;

import com.incluyelab.model.Discapacidad;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.List;

/**
 * DAO CRUD para el catálogo {@code discapacidades} mediante procedimientos almacenados
 * ({@code sp_discapacidad_listar}, {@code sp_discapacidad_crear},
 * {@code sp_discapacidad_actualizar} y {@code sp_discapacidad_eliminar}).
 */
public class DiscapacidadDAO extends BaseDAO<Discapacidad> {

    public List<Discapacidad> listarTodos() throws SQLException {
        return listarPorProcedimiento("{CALL sp_discapacidad_listar()}");
    }

    public Discapacidad buscarPorId(int idDiscapacidad) throws SQLException {
        if (idDiscapacidad <= 0) {
            return null;
        }
        String sql = "SELECT d.id_discapacidad, d.codigo, d.nombre, "
                + "((SELECT COUNT(*) FROM perfiles_postulantes p WHERE p.id_discapacidad = d.id_discapacidad) "
                + "+ (SELECT COUNT(*) FROM verificaciones_conadis v WHERE v.id_discapacidad = d.id_discapacidad)) AS total_usos "
                + "FROM discapacidades d WHERE d.id_discapacidad = ?";
        return consultarUno(sql, idDiscapacidad);
    }

    public int crear(String codigo, String nombre, int actorId) throws SQLException {
        String codigoLimpio = validarCodigo(codigo);
        String nombreLimpio = validarNombre(nombre);
        return ejecutarEnTransaccion(cn -> {
            autorizarAdministrador(cn, actorId);
            try (CallableStatement cs = cn.prepareCall("{CALL sp_discapacidad_crear(?, ?, ?)}")) {
                cs.setString(1, codigoLimpio);
                cs.setString(2, nombreLimpio);
                cs.registerOutParameter(3, Types.INTEGER);
                cs.execute();
                return cs.getInt(3);
            }
        });
    }

    public void actualizar(int idDiscapacidad, String codigo, String nombre, int actorId) throws SQLException {
        if (idDiscapacidad <= 0) {
            throw new IllegalArgumentException("Selecciona una discapacidad válida.");
        }
        String codigoLimpio = validarCodigo(codigo);
        String nombreLimpio = validarNombre(nombre);
        ejecutarEnTransaccionVoid(cn -> {
            autorizarAdministrador(cn, actorId);
            llamarProcedimiento(cn, "{CALL sp_discapacidad_actualizar(?, ?, ?)}",
                    idDiscapacidad, codigoLimpio, nombreLimpio);
        });
    }

    public void eliminar(int idDiscapacidad, int actorId) throws SQLException {
        if (idDiscapacidad <= 0) {
            throw new IllegalArgumentException("Selecciona una discapacidad válida.");
        }
        ejecutarEnTransaccionVoid(cn -> {
            autorizarAdministrador(cn, actorId);
            llamarProcedimiento(cn, "{CALL sp_discapacidad_eliminar(?)}", idDiscapacidad);
        });
    }

    @Override
    protected Discapacidad mapear(ResultSet rs) throws SQLException {
        Discapacidad d = new Discapacidad();
        d.setIdDiscapacidad(rs.getInt("id_discapacidad"));
        d.setCodigo(rs.getString("codigo"));
        d.setNombre(rs.getString("nombre"));
        try {
            d.setTotalUsos(rs.getInt("total_usos"));
        } catch (SQLException ignored) {
            d.setTotalUsos(0);
        }
        return d;
    }

    private void autorizarAdministrador(Connection cn, int actorId) throws SQLException {
        String sql = "SELECT 1 FROM usuarios WHERE id_usuario = ? AND rol = 'ADMIN' AND estado = 'activo' FOR UPDATE";
        if (!existe(cn, sql, actorId)) {
            throw new IllegalArgumentException("La cuenta ya no tiene acceso administrativo.");
        }
    }

    private String validarCodigo(String codigo) {
        String limpio = codigo == null ? "" : codigo.trim().toLowerCase();
        if (!limpio.matches("^[a-z0-9_]{2,40}$")) {
            throw new IllegalArgumentException(
                    "El código debe tener entre 2 y 40 caracteres (solo letras minúsculas, números y guion bajo).");
        }
        return limpio;
    }

    private String validarNombre(String nombre) {
        String limpio = nombre == null ? "" : nombre.trim();
        if (limpio.length() < 2 || limpio.length() > 180) {
            throw new IllegalArgumentException("El nombre debe tener entre 2 y 180 caracteres.");
        }
        return limpio;
    }
}
