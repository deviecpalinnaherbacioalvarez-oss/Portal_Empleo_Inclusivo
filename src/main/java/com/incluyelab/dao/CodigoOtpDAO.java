package com.incluyelab.dao;

import com.incluyelab.model.CodigoOtp;
import com.incluyelab.security.Passwords;
import com.incluyelab.service.Configuracion;
import com.incluyelab.service.CorreoOtpService;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Arrays;
import java.util.List;

/**
 * DAO para la entidad {@link CodigoOtp} (tabla {@code codigos_otp}).
 * Administra la generación, consulta, control de reenvíos y validación segura de códigos OTP de 6 dígitos
 * tanto para verificación inicial de correo ({@code VERIFICACION_CORREO}) como para 2FA ({@code ACCESO_2FA}).
 */
public class CodigoOtpDAO extends BaseDAO<CodigoOtp> {

    public static final String TIPO_VERIFICACION_CORREO = "VERIFICACION_CORREO";
    public static final String TIPO_ACCESO_2FA = "ACCESO_2FA";
    public static final String TIPO_RECUPERACION_CLAVE = "RECUPERACION_CLAVE";
    public static final int MINUTOS_EXPIRACION = 5;
    public static final int COOLDOWN_REENVIO_SEGUNDOS = 60;
    public static final int MAX_INTENTOS = 5;

    private static final List<String> TIPOS_VALIDOS = Arrays.asList(
            TIPO_VERIFICACION_CORREO,
            TIPO_ACCESO_2FA,
            TIPO_RECUPERACION_CLAVE
    );

    public static class ResultadoOtp {
        private final boolean exito;
        private final String mensaje;

        private ResultadoOtp(boolean exito, String mensaje) {
            this.exito = exito;
            this.mensaje = mensaje;
        }

        public static ResultadoOtp exito() {
            return new ResultadoOtp(true, "Código verificado correctamente.");
        }

        public static ResultadoOtp error(String mensaje) {
            return new ResultadoOtp(false, mensaje);
        }

        public boolean isExito() { return exito; }
        public String getMensaje() { return mensaje; }
    }

    // ==================== CREATE ====================

    /**
     * Genera un código OTP numérico aleatorio de 6 dígitos con vigencia de 5 minutos
     * y lo almacena hasheado mediante PBKDF2 en {@code codigos_otp}.
     */
    public String generarOtp(int idUsuario, String correo, String tipo) throws SQLException {
        int minutos = Math.max(1, Configuracion.getInt(Configuracion.OTP_MINUTOS_VIGENCIA, MINUTOS_EXPIRACION));
        return generarOtp(idUsuario, correo, tipo, minutos);
    }

    public String generarOtp(int idUsuario, String correo, String tipo, int minutosExpiracion) throws SQLException {
        return ejecutarEnTransaccion(cn -> generarOtp(cn, idUsuario, correo, tipo, minutosExpiracion));
    }

    String generarOtp(Connection cn, int idUsuario, String correo, String tipo, int minutosExpiracion) throws SQLException {
        String tipoNormalizado = normalizarTipo(tipo);
        int minutos = Math.max(1, minutosExpiracion);
        String codigoPlano = CorreoOtpService.generarCodigo6Digitos();

        CodigoOtp otp = new CodigoOtp();
        otp.setIdUsuario(idUsuario);
        otp.setCorreo(correo.trim().toLowerCase());
        otp.setCodigo(Passwords.hash(codigoPlano));
        otp.setTipo(tipoNormalizado);
        otp.setIntentos(0);
        otp.setEstado("PENDIENTE");

        String sqlExpirar = "UPDATE codigos_otp SET estado = 'EXPIRADO' "
                + "WHERE id_usuario = ? AND tipo = ? AND estado = 'PENDIENTE'";
        try (PreparedStatement ps = cn.prepareStatement(sqlExpirar)) {
            asignarParametros(ps, otp.getIdUsuario(), otp.getTipo());
            ps.executeUpdate();
        }

        String sqlInsertar = "INSERT INTO codigos_otp"
                + "(id_usuario, correo, codigo, tipo, intentos, estado, fecha_expiracion) "
                + "VALUES(?, ?, ?, ?, ?, ?, DATE_ADD(NOW(), INTERVAL ? MINUTE))";
        try (PreparedStatement ps = cn.prepareStatement(sqlInsertar, Statement.RETURN_GENERATED_KEYS)) {
            asignarParametros(ps, otp.getIdUsuario(), otp.getCorreo(), otp.getCodigo(),
                    otp.getTipo(), otp.getIntentos(), otp.getEstado(), minutos);
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) {
                    otp.setIdOtp(rs.getInt(1));
                }
            }
        }
        return codigoPlano;
    }

    // ==================== READ ====================

    public CodigoOtp buscarPorId(int idOtp) throws SQLException {
        String sql = "SELECT id_otp, id_usuario, correo, codigo, tipo, intentos, estado, "
                + "fecha_creacion, fecha_expiracion "
                + "FROM codigos_otp WHERE id_otp = ?";
        return consultarUno(sql, idOtp);
    }

    public boolean existeOtpPendiente(int idUsuario, String tipo) throws SQLException {
        String tipoNormalizado = normalizarTipo(tipo);
        String sql = "SELECT id_otp, id_usuario, correo, codigo, tipo, intentos, estado, "
                + "fecha_creacion, fecha_expiracion "
                + "FROM codigos_otp "
                + "WHERE id_usuario = ? AND tipo = ? AND estado = 'PENDIENTE' AND NOW() <= fecha_expiracion "
                + "ORDER BY id_otp DESC LIMIT 1";
        return consultarUno(sql, idUsuario, tipoNormalizado) != null;
    }

    /**
     * Segundos restantes hasta que venza el OTP pendiente actual (0 si ya expiró o no existe).
     */
    public int segundosRestantesExpiracion(int idUsuario, String tipo) throws SQLException {
        String tipoNormalizado = normalizarTipo(tipo);
        String sql = "SELECT GREATEST(0, TIMESTAMPDIFF(SECOND, NOW(), fecha_expiracion)) AS restantes "
                + "FROM codigos_otp "
                + "WHERE id_usuario = ? AND tipo = ? AND estado = 'PENDIENTE' "
                + "ORDER BY id_otp DESC LIMIT 1";
        try (var cn = obtenerConexion();
             var ps = cn.prepareStatement(sql)) {
            asignarParametros(ps, idUsuario, tipoNormalizado);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Math.max(0, rs.getInt("restantes")) : 0;
            }
        }
    }

    /**
     * Segundos restantes de espera antes de permitir el reenvío de un nuevo código OTP.
     */
    public int segundosParaReenvio(int idUsuario, String tipo) throws SQLException {
        String tipoNormalizado = normalizarTipo(tipo);
        String sql = "SELECT TIMESTAMPDIFF(SECOND, fecha_creacion, NOW()) AS transcurridos "
                + "FROM codigos_otp "
                + "WHERE id_usuario = ? AND tipo = ? AND estado = 'PENDIENTE' "
                + "ORDER BY id_otp DESC LIMIT 1";
        try (var cn = obtenerConexion();
             var ps = cn.prepareStatement(sql)) {
            asignarParametros(ps, idUsuario, tipoNormalizado);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return 0;
                }
                int transcurridos = Math.max(0, rs.getInt("transcurridos"));
                return Math.max(0, COOLDOWN_REENVIO_SEGUNDOS - transcurridos);
            }
        }
    }

    // ==================== UPDATE ====================

    public ResultadoOtp verificarOtp(int idUsuario, String codigoIngresado) throws SQLException {
        return verificarOtp(idUsuario, codigoIngresado, TIPO_VERIFICACION_CORREO);
    }

    /**
     * Valida el código OTP ingresado por el usuario según el flujo ({@code VERIFICACION_CORREO} o {@code ACCESO_2FA})
     * con protección anti-fuerza bruta (máximo 5 intentos).
     */
    public ResultadoOtp verificarOtp(int idUsuario, String codigoIngresado, String tipo) throws SQLException {
        if (codigoIngresado == null || !codigoIngresado.trim().matches("^[0-9]{6}$")) {
            return ResultadoOtp.error("Ingresa el código numérico completo de 6 dígitos.");
        }
        String tipoNormalizado = normalizarTipo(tipo);
        String codigoLimpio = codigoIngresado.trim();

        return ejecutarEnTransaccion(cn -> {
            String sqlBuscar = "SELECT id_otp, id_usuario, correo, codigo, tipo, intentos, estado, "
                    + "fecha_creacion, fecha_expiracion, (NOW() > fecha_expiracion) AS expirado "
                    + "FROM codigos_otp "
                    + "WHERE id_usuario = ? AND tipo = ? AND estado = 'PENDIENTE' "
                    + "ORDER BY id_otp DESC LIMIT 1 FOR UPDATE";

            CodigoOtp otp;
            boolean expirado;
            try (PreparedStatement ps = cn.prepareStatement(sqlBuscar)) {
                asignarParametros(ps, idUsuario, tipoNormalizado);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        return ResultadoOtp.error("No hay ningún código de verificación activo. Solicita un nuevo código.");
                    }
                    otp = mapear(rs);
                    expirado = rs.getBoolean("expirado");
                }
            }

            int minutosVigencia = Math.max(1, Configuracion.getInt(Configuracion.OTP_MINUTOS_VIGENCIA, MINUTOS_EXPIRACION));
            int maxIntentos = Math.max(1, Configuracion.getInt(Configuracion.OTP_MAX_INTENTOS, MAX_INTENTOS));

            if (expirado) {
                try (PreparedStatement ps = cn.prepareStatement(
                        "UPDATE codigos_otp SET estado = 'EXPIRADO' WHERE id_otp = ?")) {
                    ps.setInt(1, otp.getIdOtp());
                    ps.executeUpdate();
                }
                return ResultadoOtp.error("El código ha caducado (duración " + minutosVigencia + " min). Presiona 'Reenviar código OTP'.");
            }

            if (otp.getIntentos() >= maxIntentos) {
                try (PreparedStatement ps = cn.prepareStatement(
                        "UPDATE codigos_otp SET estado = 'BLOQUEADO' WHERE id_otp = ?")) {
                    ps.setInt(1, otp.getIdOtp());
                    ps.executeUpdate();
                }
                return ResultadoOtp.error("Has superado el límite de intentos fallidos. Solicita un nuevo código OTP.");
            }

            if (!Passwords.matches(codigoLimpio, otp.getCodigo())) {
                int nuevosIntentos = otp.getIntentos() + 1;
                String nuevoEstado = nuevosIntentos >= maxIntentos ? "BLOQUEADO" : "PENDIENTE";
                try (PreparedStatement ps = cn.prepareStatement(
                        "UPDATE codigos_otp SET intentos = ?, estado = ? WHERE id_otp = ?")) {
                    asignarParametros(ps, nuevosIntentos, nuevoEstado, otp.getIdOtp());
                    ps.executeUpdate();
                }
                int restantes = Math.max(0, maxIntentos - nuevosIntentos);
                return ResultadoOtp.error("Código OTP incorrecto."
                        + (restantes > 0
                                ? " Te quedan " + restantes + " intentos."
                                : " Se ha bloqueado este código; solicita uno nuevo."));
            }

            try (PreparedStatement ps = cn.prepareStatement(
                    "UPDATE codigos_otp SET estado = 'VERIFICADO' WHERE id_otp = ?")) {
                ps.setInt(1, otp.getIdOtp());
                ps.executeUpdate();
            }

            if (TIPO_VERIFICACION_CORREO.equals(tipoNormalizado)) {
                try (PreparedStatement ps = cn.prepareStatement(
                        "UPDATE usuarios SET correo_verificado = 1 WHERE id_usuario = ?")) {
                    ps.setInt(1, idUsuario);
                    ps.executeUpdate();
                }
            }

            return ResultadoOtp.exito();
        });
    }

    // ==================== MAPPER ====================

    @Override
    protected CodigoOtp mapear(ResultSet rs) throws SQLException {
        CodigoOtp otp = new CodigoOtp();
        otp.setIdOtp(rs.getInt("id_otp"));
        otp.setIdUsuario(rs.getInt("id_usuario"));
        otp.setCorreo(rs.getString("correo"));
        otp.setCodigo(rs.getString("codigo"));
        otp.setTipo(rs.getString("tipo"));
        otp.setIntentos(rs.getInt("intentos"));
        otp.setEstado(rs.getString("estado"));
        otp.setFechaCreacion(fechaHora(rs, "fecha_creacion"));
        otp.setFechaExpiracion(fechaHora(rs, "fecha_expiracion"));
        return otp;
    }

    private String normalizarTipo(String tipo) {
        if (tipo == null || tipo.trim().isEmpty()) {
            return TIPO_VERIFICACION_CORREO;
        }
        String limpio = tipo.trim().toUpperCase();
        if (!TIPOS_VALIDOS.contains(limpio)) {
            throw new IllegalArgumentException("Tipo de código OTP no válido.");
        }
        return limpio;
    }
}
