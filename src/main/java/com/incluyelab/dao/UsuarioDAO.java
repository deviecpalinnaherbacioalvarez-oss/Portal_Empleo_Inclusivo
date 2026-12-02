package com.incluyelab.dao;

import com.incluyelab.model.Usuario;
import com.incluyelab.security.Passwords;
import com.incluyelab.security.Roles;
import com.incluyelab.service.AlmacenCarnetConadis;
import com.incluyelab.service.Configuracion;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

/**
 * DAO para la entidad {@link Usuario}.
 * Centraliza autenticación, registro público, gestión administrativa de cuentas internas
 * y actualización de credenciales.
 */
public class UsuarioDAO extends BaseDAO<Usuario> implements CrudDAO<Usuario> {

    // ==================== CRUD (interfaz CrudDAO) ====================
    // CRUD de cuentas internas que administra el Administrador Central.

    @Override
    public void create(Usuario obj, int actorId) throws SQLException {
        crearInterno(obj, actorId);
    }

    @Override
    public Usuario read(int id) throws SQLException {
        return buscarPorId(id);
    }

    @Override
    public void update(Usuario obj, int actorId) throws SQLException {
        if (!actualizarInterno(obj, actorId)) {
            throw new IllegalArgumentException("La cuenta seleccionada ya no existe.");
        }
    }

    @Override
    public void delete(int id, int actorId) throws SQLException {
        if (!eliminar(id, actorId)) {
            throw new IllegalArgumentException("La cuenta seleccionada ya no existe.");
        }
    }

    @Override
    public List<Usuario> listar() throws SQLException {
        return listarTodos();
    }

    private final VerificacionConadisDAO conadisDao;
    private final NotificacionDAO notificacionDao;
    private final CodigoOtpDAO otpDao;

    public UsuarioDAO() {
        this(new VerificacionConadisDAO(), new NotificacionDAO(), new CodigoOtpDAO());
    }

    public UsuarioDAO(VerificacionConadisDAO conadisDao, NotificacionDAO notificacionDao) {
        this(conadisDao, notificacionDao, new CodigoOtpDAO());
    }

    public UsuarioDAO(VerificacionConadisDAO conadisDao, NotificacionDAO notificacionDao, CodigoOtpDAO otpDao) {
        this.conadisDao = conadisDao;
        this.notificacionDao = notificacionDao;
        this.otpDao = otpDao;
    }

    public static final class RegistroConOtp {
        private final int idUsuario;
        private final String codigoOtp;

        RegistroConOtp(int idUsuario, String codigoOtp) {
            this.idUsuario = idUsuario;
            this.codigoOtp = codigoOtp;
        }

        public int getIdUsuario() { return idUsuario; }
        public String getCodigoOtp() { return codigoOtp; }
    }

    public static final class ResultadoLogin {
        public enum Estado { EXITO, INVALIDO, BLOQUEADO, TEMPORAL_EXPIRADA }

        private final Estado estado;
        private final Usuario usuario;
        private final int intentosRestantes;
        private final long segundosBloqueo;

        private ResultadoLogin(Estado estado, Usuario usuario, int intentosRestantes, long segundosBloqueo) {
            this.estado = estado;
            this.usuario = usuario;
            this.intentosRestantes = intentosRestantes;
            this.segundosBloqueo = segundosBloqueo;
        }

        public static ResultadoLogin exito(Usuario usuario) {
            return new ResultadoLogin(Estado.EXITO, usuario, 3, 0);
        }

        public static ResultadoLogin invalido(int restantes) {
            return new ResultadoLogin(Estado.INVALIDO, null, restantes, 0);
        }

        public static ResultadoLogin bloqueado(long segundos) {
            return new ResultadoLogin(Estado.BLOQUEADO, null, 0, segundos);
        }

        public static ResultadoLogin temporalExpirada() {
            return new ResultadoLogin(Estado.TEMPORAL_EXPIRADA, null, 0, 0);
        }

        public Estado getEstado() { return estado; }
        public Usuario getUsuario() { return usuario; }
        public int getIntentosRestantes() { return intentosRestantes; }
        public long getSegundosBloqueo() { return segundosBloqueo; }
    }

    // ==================== CREATE ====================

    public int registrar(Usuario usuario) throws SQLException {
        return registrar(usuario, null, null);
    }

    public int registrar(Usuario usuario, String rui, String foto) throws SQLException {
        if (usuario == null || !Roles.esRegistroPublico(usuario.getRol())) {
            throw new IllegalArgumentException("El registro publico solo permite cuentas de postulante o empresa.");
        }
        Passwords.requireStrong(usuario.getContrasena());
        String passwordHash = Passwords.hash(usuario.getContrasena());
        return ejecutarEnTransaccion(cn -> insertarCuentaEnConexion(cn, usuario, passwordHash, rui, foto, null, false));
    }

    /**
     * Crea la cuenta definitiva una vez que el correo electrónico ya fue verificado mediante OTP.
     * Evita insertar usuarios o bloquear RUIs antes de confirmar el código de 6 dígitos.
     */
    public int registrarCuentaVerificada(Usuario usuario, String passwordHash, String rui, String foto) throws SQLException {
        return registrarCuentaVerificada(usuario, passwordHash, rui, foto, null);
    }

    /** Igual que el anterior, pero guarda el RUC en la ficha de la empresa (cuentas EMPRESA). */
    public int registrarCuentaVerificada(Usuario usuario, String passwordHash, String rui, String foto, String ruc) throws SQLException {
        if (usuario == null || !Roles.esRegistroPublico(usuario.getRol())) {
            throw new IllegalArgumentException("El registro publico solo permite cuentas de postulante o empresa.");
        }
        if (passwordHash == null || !passwordHash.startsWith("pbkdf2$")) {
            throw new IllegalArgumentException("Credencial protegida no válida.");
        }
        return ejecutarEnTransaccion(cn -> insertarCuentaEnConexion(cn, usuario, passwordHash, rui, foto, ruc, true));
    }

    /** Indica si ya existe una empresa registrada con ese RUC. */
    public boolean existeRuc(String ruc) throws SQLException {
        if (ruc == null || ruc.isEmpty()) {
            return false;
        }
        try (Connection cn = obtenerConexion();
             PreparedStatement ps = cn.prepareStatement("SELECT 1 FROM empresas WHERE ruc = ?")) {
            ps.setString(1, ruc);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    /**
     * Registra la cuenta (junto con empresa o solicitud CONADIS) y genera su OTP inicial
     * dentro de una sola transacción atómica para evitar cuentas incompletas si falla el OTP.
     */
    public RegistroConOtp registrarConOtp(Usuario usuario, String rui, String foto) throws SQLException {
        if (usuario == null || !Roles.esRegistroPublico(usuario.getRol())) {
            throw new IllegalArgumentException("El registro publico solo permite cuentas de postulante o empresa.");
        }
        Passwords.requireStrong(usuario.getContrasena());
        String passwordHash = Passwords.hash(usuario.getContrasena());
        int minutosOtp = Math.max(1, Configuracion.getInt(Configuracion.OTP_MINUTOS_VIGENCIA, CodigoOtpDAO.MINUTOS_EXPIRACION));
        return ejecutarEnTransaccion(cn -> {
            int id = insertarCuentaEnConexion(cn, usuario, passwordHash, rui, foto, null, false);
            String codigoOtp = otpDao.generarOtp(
                    cn, id, usuario.getCorreo(),
                    CodigoOtpDAO.TIPO_VERIFICACION_CORREO, minutosOtp);
            return new RegistroConOtp(id, codigoOtp);
        });
    }

    private int insertarCuentaEnConexion(
            Connection cn,
            Usuario usuario,
            String passwordHash,
            String rui,
            String foto,
            String ruc,
            boolean correoVerificado) throws SQLException {
        String nombreLimpio = usuario.getNombre() == null ? "" : usuario.getNombre().trim();
        String correoLimpio = usuario.getCorreo() == null ? "" : usuario.getCorreo().trim().toLowerCase();
        usuario.setNombre(nombreLimpio);
        usuario.setCorreo(correoLimpio);

        int id;
        String sqlUsuario = "INSERT INTO usuarios(nombre, correo, contrasena, rol, estado, correo_verificado) "
                + "VALUES(?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = cn.prepareStatement(sqlUsuario, Statement.RETURN_GENERATED_KEYS)) {
            asignarParametros(ps,
                    nombreLimpio,
                    correoLimpio,
                    passwordHash,
                    usuario.getRol(),
                    "activo",
                    correoVerificado ? 1 : 0);
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (!rs.next()) {
                    throw new SQLException("No se genero la cuenta");
                }
                id = rs.getInt(1);
            }
        }

        if (Roles.EMPRESA.equals(usuario.getRol())) {
            if (ruc != null) {
                try (PreparedStatement ps = cn.prepareStatement("SELECT 1 FROM empresas WHERE ruc = ?")) {
                    ps.setString(1, ruc);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            throw new IllegalArgumentException("Ese RUC ya pertenece a una empresa registrada. Ingresa con esa cuenta o revisa el número.");
                        }
                    }
                }
            }
            // Sin RUC (altas internas o antiguas) se conserva el marcador de ficha incompleta.
            String sqlEmpresa = "INSERT INTO empresas(id_usuario, razon_social, ruc, sector, sello_inclusivo, estado_revision) "
                    + "VALUES(?, ?, ?, '', 'Pendiente', 'pendiente')";
            try (PreparedStatement ps = cn.prepareStatement(sqlEmpresa)) {
                asignarParametros(ps, id, nombreLimpio, ruc == null ? "00000000000" : ruc);
                ps.executeUpdate();
            }
        }

        if (Roles.POSTULANTE.equals(usuario.getRol())) {
            conadisDao.enviarSolicitud(cn, id, rui, foto);
        }
        usuario.setIdUsuario(id);
        return id;
    }

    public int crearInterno(Usuario usuario, int actorId) throws SQLException {
        if (usuario == null || !Roles.esValido(usuario.getRol())) {
            throw new IllegalArgumentException("Rol no autorizado.");
        }
        if (!Roles.esInterno(usuario.getRol())) {
            throw new IllegalArgumentException("El Administrador Central solo puede crear cuentas internas.");
        }

        return ejecutarEnTransaccion(cn -> {
            autorizarAdministrador(cn, actorId);
            try (CallableStatement cs = cn.prepareCall("{CALL sp_usuario_crear_interno(?, ?, ?, ?, ?, ?)}")) {
                asignarParametros(cs,
                        usuario.getNombre(),
                        usuario.getCorreo(),
                        Passwords.hash(usuario.getContrasena()),
                        usuario.getRol(),
                        usuario.getEstado());
                cs.registerOutParameter(6, Types.INTEGER);
                cs.execute();
                int nuevoId = cs.getInt(6);
                usuario.setIdUsuario(nuevoId);
                return nuevoId;
            }
        });
    }

    // ==================== READ ====================

    public List<Usuario> listarTodos() throws SQLException {
        List<Usuario> usuarios = new ArrayList<>();
        try (Connection cn = obtenerConexion();
             CallableStatement cs = cn.prepareCall("{CALL sp_usuario_listar()}");
             ResultSet rs = cs.executeQuery()) {
            while (rs.next()) {
                usuarios.add(mapearListado(rs));
            }
        }
        return usuarios;
    }

    public Usuario buscarPorId(int idUsuario) throws SQLException {
        String sql = "SELECT id_usuario, nombre, correo, contrasena, rol, estado, "
                + "requiere_cambio_clave, correo_verificado "
                + "FROM usuarios WHERE id_usuario = ?";
        return consultarUno(sql, idUsuario);
    }

    public Usuario buscarPorCorreo(String correo) throws SQLException {
        if (correo == null || correo.trim().isEmpty()) {
            return null;
        }
        String sql = "SELECT id_usuario, nombre, correo, contrasena, rol, estado, "
                + "requiere_cambio_clave, correo_verificado "
                + "FROM usuarios WHERE LOWER(correo) = ?";
        return consultarUno(sql, correo.trim().toLowerCase());
    }

    public Usuario obtenerActivo(int idUsuario) throws SQLException {
        String sql = "SELECT id_usuario, nombre, correo, contrasena, rol, estado, "
                + "requiere_cambio_clave, correo_verificado "
                + "FROM usuarios WHERE id_usuario = ? AND estado = 'activo'";
        Usuario usuario = consultarUno(sql, idUsuario);
        if (usuario == null) {
            return null;
        }
        if (Roles.POSTULANTE.equals(usuario.getRol())) {
            try {
                usuario.setConadisEstado(conadisDao.estado(idUsuario));
            } catch (Exception ex) {
                usuario.setConadisEstado("SIN_ENVIAR");
            }
        } else {
            usuario.setConadisEstado("NO_APLICA");
        }
        return usuario;
    }

    public boolean esAdministradorActivo(int idUsuario) throws SQLException {
        try (Connection cn = obtenerConexion()) {
            return existe(cn,
                    "SELECT 1 FROM usuarios WHERE id_usuario = ? AND rol = 'ADMIN' AND estado = 'activo'",
                    idUsuario);
        }
    }

    public ResultadoLogin autenticar(String correo, String contrasena) throws SQLException {
        if (correo == null || contrasena == null || correo.length() > 150 || contrasena.length() > 100) {
            return ResultadoLogin.invalido(-1);
        }

        return ejecutarEnTransaccion(cn -> {
            String sqlLogin = "SELECT id_usuario, nombre, correo, contrasena, rol, estado, "
                    + "requiere_cambio_clave, correo_verificado, intentos_fallidos, "
                    + "bloqueado_hasta, clave_temporal_expira, "
                    + "(bloqueado_hasta IS NOT NULL AND bloqueado_hasta > NOW()) AS bloqueado, "
                    + "GREATEST(0, TIMESTAMPDIFF(SECOND, NOW(), bloqueado_hasta)) AS segundos "
                    + "FROM usuarios WHERE correo = ? FOR UPDATE";

            try (PreparedStatement ps = cn.prepareStatement(sqlLogin)) {
                ps.setString(1, correo.trim().toLowerCase());
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next() || !"activo".equals(rs.getString("estado"))) {
                        return ResultadoLogin.invalido(-1);
                    }
                    int id = rs.getInt("id_usuario");
                    if (rs.getBoolean("bloqueado")) {
                        return ResultadoLogin.bloqueado(Math.max(1, rs.getLong("segundos")));
                    }

                    int intentos = rs.getTimestamp("bloqueado_hasta") != null ? 0 : rs.getInt("intentos_fallidos");
                    if (Passwords.matches(contrasena, rs.getString("contrasena"))) {
                        Timestamp expira = rs.getTimestamp("clave_temporal_expira");
                        if (rs.getBoolean("requiere_cambio_clave")
                                && expira != null
                                && !expira.after(new Timestamp(System.currentTimeMillis()))) {
                            return ResultadoLogin.temporalExpirada();
                        }
                        try (PreparedStatement reset = cn.prepareStatement(
                                "UPDATE usuarios SET intentos_fallidos = 0, bloqueado_hasta = NULL, motivo_bloqueo = '' WHERE id_usuario = ?")) {
                            reset.setInt(1, id);
                            reset.executeUpdate();
                        }
                        return ResultadoLogin.exito(mapear(rs));
                    }

                    intentos++;
                    int maxIntentos = Math.max(1, Configuracion.getInt(Configuracion.LOGIN_MAX_INTENTOS, 3));
                    int minutosBloqueo = Math.max(5, Configuracion.getInt(Configuracion.LOGIN_MINUTOS_BLOQUEO, 60));
                    if (intentos >= maxIntentos) {
                        String sqlLock = "UPDATE usuarios SET intentos_fallidos = ?, "
                                + "bloqueado_hasta = DATE_ADD(NOW(), INTERVAL ? MINUTE), "
                                + "motivo_bloqueo = ? "
                                + "WHERE id_usuario = ?";
                        try (PreparedStatement lock = cn.prepareStatement(sqlLock)) {
                            lock.setInt(1, intentos);
                            lock.setInt(2, minutosBloqueo);
                            lock.setString(3, maxIntentos + " intentos fallidos consecutivos de inicio de sesión.");
                            lock.setInt(4, id);
                            lock.executeUpdate();
                        }
                        notificacionDao.registrar(cn, id, "ACTIVIDAD_SOSPECHOSA",
                                "Cuenta bloqueada temporalmente por seguridad",
                                "Detectamos " + maxIntentos + " intentos fallidos y protegimos tu cuenta durante "
                                        + minutosBloqueo + " minutos.");
                        return ResultadoLogin.bloqueado(minutosBloqueo * 60L);
                    }

                    try (PreparedStatement fail = cn.prepareStatement(
                            "UPDATE usuarios SET intentos_fallidos = ?, bloqueado_hasta = NULL WHERE id_usuario = ?")) {
                        fail.setInt(1, intentos);
                        fail.setInt(2, id);
                        fail.executeUpdate();
                    }
                    return ResultadoLogin.invalido(-1);
                }
            }
        });
    }

    // ==================== UPDATE ====================

    public boolean actualizarInterno(Usuario usuario, int actorId) throws SQLException {
        if (usuario == null || usuario.getIdUsuario() <= 0) {
            throw new IllegalArgumentException("Selecciona un usuario válido.");
        }
        String rol = usuario.getRol();
        if (!Roles.esValido(rol)) {
            throw new IllegalArgumentException("Rol no autorizado.");
        }
        if (usuario.getIdUsuario() == actorId && (!Roles.ADMINISTRADOR_CENTRAL.equals(rol) || !"activo".equals(usuario.getEstado()))) {
            throw new IllegalArgumentException("Tu propia cuenta debe conservar el rol Administrador y el estado activo.");
        }

        return ejecutarEnTransaccion(cn -> {
            autorizarAdministrador(cn, actorId);

            String rolActual;
            try (PreparedStatement ps = cn.prepareStatement("SELECT rol FROM usuarios WHERE id_usuario = ? FOR UPDATE")) {
                ps.setInt(1, usuario.getIdUsuario());
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new IllegalArgumentException("La cuenta ya no existe.");
                    }
                    rolActual = rs.getString(1);
                }
            }

            if (Roles.EMPRESA.equals(rolActual)) {
                throw new IllegalArgumentException("Las cuentas empresariales son administradas por sus representantes.");
            }
            if (Roles.POSTULANTE.equals(rolActual) && !Roles.POSTULANTE.equals(rol)) {
                throw new IllegalArgumentException("El rol Postulante no puede modificarse desde Administracion.");
            }
            if (Roles.esInterno(rolActual) && !Roles.esInterno(rol)) {
                throw new IllegalArgumentException("Una cuenta interna solo puede recibir otro rol interno autorizado.");
            }
            if (usuario.getIdUsuario() == actorId && !rolActual.equals(rol)) {
                throw new IllegalArgumentException("No puedes modificar tu propio rol.");
            }

            String clavePlana = usuario.getContrasena() == null ? "" : usuario.getContrasena();
            String hash = clavePlana.isEmpty() ? null : Passwords.hash(clavePlana);
            llamarProcedimiento(cn, "{CALL sp_usuario_actualizar_interno(?, ?, ?, ?, ?, ?)}",
                    usuario.getIdUsuario(),
                    usuario.getNombre(),
                    usuario.getCorreo(),
                    hash,
                    rol,
                    usuario.getEstado());
            return true;
        });
    }

    public boolean desactivar(int idUsuario, int actorId) throws SQLException {
        return ejecutarEnTransaccion(cn -> {
            autorizarAdministrador(cn, actorId);
            if (idUsuario == actorId) {
                throw new IllegalArgumentException("No puedes desactivar tu propia cuenta.");
            }
            llamarProcedimiento(cn, "{CALL sp_usuario_desactivar(?)}", idUsuario);
            return true;
        });
    }

    public void cambiarContrasena(Usuario usuario, String actual, String nueva) throws SQLException {
        Passwords.requireStrong(nueva);

        ejecutarEnTransaccionVoid(cn -> {
            String sqlGuardia = "SELECT contrasena, rol, requiere_cambio_clave, clave_temporal_expira "
                    + "FROM usuarios WHERE id_usuario = ? AND estado = 'activo' FOR UPDATE";
            try (PreparedStatement ps = cn.prepareStatement(sqlGuardia)) {
                ps.setInt(1, usuario.getIdUsuario());
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next() || !usuario.getRol().equals(rs.getString("rol"))) {
                        throw new IllegalArgumentException("Tu acceso cambio. Inicia sesion nuevamente.");
                    }
                    String stored = rs.getString("contrasena");
                    Timestamp expira = rs.getTimestamp("clave_temporal_expira");
                    if (rs.getBoolean("requiere_cambio_clave")
                            && expira != null
                            && !expira.after(new Timestamp(System.currentTimeMillis()))) {
                        throw new IllegalArgumentException("La contraseña temporal venció. Solicita una nueva a Soporte Técnico.");
                    }
                    if (!Passwords.version(stored).equals(usuario.getCredencialVersion())
                            || !Passwords.matches(actual, stored)) {
                        throw new IllegalArgumentException("La contrasena actual no es correcta. No se realizaron cambios.");
                    }
                    if (Passwords.matches(nueva, stored)) {
                        throw new IllegalArgumentException("Elige una contrasena diferente a la actual.");
                    }
                }
            }

            String sqlUpdate = "UPDATE usuarios "
                    + "SET contrasena = ?, intentos_fallidos = 0, bloqueado_hasta = NULL, "
                    + "motivo_bloqueo = '', requiere_cambio_clave = 0, clave_temporal_expira = NULL "
                    + "WHERE id_usuario = ?";
            try (PreparedStatement ps = cn.prepareStatement(sqlUpdate)) {
                asignarParametros(ps, Passwords.hash(nueva), usuario.getIdUsuario());
                if (ps.executeUpdate() != 1) {
                    throw new SQLException("No se actualizo la cuenta");
                }
            }

            notificacionDao.registrar(cn, usuario.getIdUsuario(), "CLAVE_CAMBIADA",
                    "Contraseña actualizada",
                    "Tu contraseña fue cambiada correctamente. Si no realizaste esta acción, repórtala a Soporte Técnico.");
        });
    }

    // ==================== DELETE ====================

    public boolean eliminar(int idUsuario, int actorId) throws SQLException {
        String carnetArchivo = conadisDao.obtenerArchivoCarnet(idUsuario);
        boolean eliminado = ejecutarEnTransaccion(cn -> {
            autorizarAdministrador(cn, actorId);
            if (!existe(cn, "SELECT 1 FROM usuarios WHERE id_usuario = ? FOR UPDATE", idUsuario)) {
                throw new IllegalArgumentException("El registro ya no existe. Actualiza el listado.");
            }
            if (idUsuario == actorId) {
                throw new IllegalArgumentException("No puedes eliminar tu propia cuenta.");
            }
            llamarProcedimiento(cn, "{CALL sp_usuario_eliminar(?)}", idUsuario);
            return true;
        });
        if (eliminado) {
            AlmacenCarnetConadis.eliminarSiExiste(carnetArchivo);
        }
        return eliminado;
    }

    // ==================== MAPPER ====================

    @Override
    protected Usuario mapear(ResultSet rs) throws SQLException {
        Usuario u = new Usuario();
        u.setIdUsuario(rs.getInt("id_usuario"));
        u.setNombre(rs.getString("nombre"));
        u.setCorreo(rs.getString("correo"));
        u.setCredencialVersion(Passwords.version(rs.getString("contrasena")));
        u.setRol(rs.getString("rol"));
        u.setEstado(rs.getString("estado"));
        u.setRequiereCambioClave(rs.getBoolean("requiere_cambio_clave"));
        try {
            u.setCorreoVerificado(rs.getBoolean("correo_verificado"));
        } catch (SQLException ignored) {
            u.setCorreoVerificado(true);
        }
        return u;
    }

    private Usuario mapearListado(ResultSet rs) throws SQLException {
        Usuario u = new Usuario();
        u.setIdUsuario(rs.getInt("id_usuario"));
        u.setNombre(rs.getString("nombre"));
        u.setCorreo(rs.getString("correo"));
        u.setRol(rs.getString("rol"));
        u.setEstado(rs.getString("estado"));
        u.setRequiereCambioClave(rs.getBoolean("requiere_cambio_clave"));
        u.setCorreoVerificado(rs.getBoolean("correo_verificado"));
        return u;
    }

    private void autorizarAdministrador(Connection cn, int actorId) throws SQLException {
        String sql = "SELECT 1 FROM usuarios WHERE id_usuario = ? AND rol = 'ADMIN' AND estado = 'activo' FOR UPDATE";
        if (!existe(cn, sql, actorId)) {
            throw new IllegalArgumentException("La cuenta ya no tiene acceso administrativo.");
        }
    }
}
