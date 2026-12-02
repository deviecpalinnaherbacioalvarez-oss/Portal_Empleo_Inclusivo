package com.incluyelab.dao;

import com.incluyelab.config.Conexion;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Plantilla base para todos los DAO JDBC del sistema.
 * Centraliza la obtención de conexiones, transacciones, ejecución de consultas,
 * invocación de procedimientos almacenados y utilidades de mapeo.
 *
 * @param <T> Tipo de entidad del dominio administrada por el DAO.
 */
public abstract class BaseDAO<T> {

    @FunctionalInterface
    protected interface TransaccionCallback<R> {
        R ejecutar(Connection cn) throws SQLException;
    }

    @FunctionalInterface
    protected interface AccionTransaccional {
        void ejecutar(Connection cn) throws SQLException;
    }

    protected Connection obtenerConexion() throws SQLException {
        return Conexion.getConnection();
    }

    protected <R> R ejecutarEnTransaccion(TransaccionCallback<R> accion) throws SQLException {
        try (Connection cn = obtenerConexion()) {
            cn.setAutoCommit(false);
            try {
                R resultado = accion.ejecutar(cn);
                cn.commit();
                return resultado;
            } catch (SQLException | RuntimeException ex) {
                try {
                    cn.rollback();
                } catch (SQLException rollbackEx) {
                    ex.addSuppressed(rollbackEx);
                }
                throw ex;
            } finally {
                try {
                    cn.setAutoCommit(true);
                } catch (SQLException ignored) {
                    // Al salir del try-with-resources la conexión se cerrará o devolverá al pool.
                }
            }
        }
    }

    protected void ejecutarEnTransaccionVoid(AccionTransaccional accion) throws SQLException {
        ejecutarEnTransaccion(cn -> {
            accion.ejecutar(cn);
            return null;
        });
    }

    protected void asignarParametros(PreparedStatement ps, Object... valores) throws SQLException {
        for (int i = 0; i < valores.length; i++) {
            ps.setObject(i + 1, valores[i]);
        }
    }

    protected List<T> consultarLista(String sql, Object... valores) throws SQLException {
        List<T> lista = new ArrayList<>();
        try (Connection cn = obtenerConexion();
             PreparedStatement ps = cn.prepareStatement(sql)) {
            asignarParametros(ps, valores);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    lista.add(mapear(rs));
                }
            }
        }
        return lista;
    }

    protected T consultarUno(String sql, Object... valores) throws SQLException {
        try (Connection cn = obtenerConexion();
             PreparedStatement ps = cn.prepareStatement(sql)) {
            asignarParametros(ps, valores);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapear(rs) : null;
            }
        }
    }

    protected List<T> listarPorProcedimiento(String llamada, Object... valores) throws SQLException {
        List<T> lista = new ArrayList<>();
        try (Connection cn = obtenerConexion();
             CallableStatement cs = cn.prepareCall(llamada)) {
            asignarParametros(cs, valores);
            try (ResultSet rs = cs.executeQuery()) {
                while (rs.next()) {
                    lista.add(mapear(rs));
                }
            }
        }
        return lista;
    }

    protected void llamarProcedimiento(Connection cn, String llamada, Object... valores) throws SQLException {
        try (CallableStatement cs = cn.prepareCall(llamada)) {
            asignarParametros(cs, valores);
            cs.execute();
        }
    }

    protected boolean existe(Connection cn, String sql, Object... valores) throws SQLException {
        try (PreparedStatement ps = cn.prepareStatement(sql)) {
            asignarParametros(ps, valores);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    protected Integer enteroNullable(ResultSet rs, String columna) throws SQLException {
        int valor = rs.getInt(columna);
        return rs.wasNull() ? null : valor;
    }

    protected LocalDateTime fechaHora(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toLocalDateTime();
    }

    protected LocalDateTime fechaHora(ResultSet rs, String columna) throws SQLException {
        return fechaHora(rs.getTimestamp(columna));
    }

    /**
     * Convierte la fila actual del ResultSet en una instancia de la entidad de dominio.
     */
    protected abstract T mapear(ResultSet rs) throws SQLException;
}
