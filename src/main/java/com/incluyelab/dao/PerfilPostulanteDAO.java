package com.incluyelab.dao;

import com.incluyelab.model.PerfilPostulante;
import com.incluyelab.model.VerificacionConadis;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * DAO para la entidad {@link PerfilPostulante}.
 * Gestiona el resumen profesional, CV y foto del postulante, delegando sus colecciones
 * relacionadas a {@link ExperienciaPostulanteDAO}, {@link EducacionPostulanteDAO} y {@link CertificacionPostulanteDAO}.
 */
public class PerfilPostulanteDAO extends BaseDAO<PerfilPostulante> {

    private final ExperienciaPostulanteDAO experienciaDao;
    private final EducacionPostulanteDAO educacionDao;
    private final CertificacionPostulanteDAO certificacionDao;
    private final VerificacionConadisDAO conadisDao;

    public PerfilPostulanteDAO() {
        this(new ExperienciaPostulanteDAO(),
                new EducacionPostulanteDAO(),
                new CertificacionPostulanteDAO(),
                new VerificacionConadisDAO());
    }

    public PerfilPostulanteDAO(
            ExperienciaPostulanteDAO experienciaDao,
            EducacionPostulanteDAO educacionDao,
            CertificacionPostulanteDAO certificacionDao,
            VerificacionConadisDAO conadisDao) {
        this.experienciaDao = experienciaDao;
        this.educacionDao = educacionDao;
        this.certificacionDao = certificacionDao;
        this.conadisDao = conadisDao;
    }

    public static final class ArchivoCv {
        private final String archivo;
        private final String nombre;

        public ArchivoCv(String archivo, String nombre) {
            this.archivo = archivo;
            this.nombre = nombre;
        }

        public String getArchivo() {
            return archivo;
        }

        public String getNombre() {
            return nombre;
        }
    }

    // ==================== READ ====================

    public PerfilPostulante buscarPorUsuario(int idUsuario) throws SQLException {
        String sql = "SELECT u.id_usuario, u.nombre, u.correo, "
                + "p.telefono, p.habilidades, p.adaptacion_requerida, p.titular, "
                + "p.ubicacion, p.acerca_de, p.foto_url, p.cv_nombre, p.cv_archivo "
                + "FROM usuarios u "
                + "LEFT JOIN perfiles_postulantes p ON p.id_usuario = u.id_usuario "
                + "WHERE u.id_usuario = ? AND u.rol = 'POSTULANTE'";
        PerfilPostulante perfil = consultarUno(sql, idUsuario);
        if (perfil == null) {
            return null;
        }

        for (PerfilPostulante.Experiencia item : experienciaDao.listarPorUsuario(idUsuario)) {
            perfil.agregarExperiencia(item);
        }
        for (PerfilPostulante.Educacion item : educacionDao.listarPorUsuario(idUsuario)) {
            perfil.agregarEducacion(item);
        }
        for (PerfilPostulante.Certificacion item : certificacionDao.listarPorUsuario(idUsuario)) {
            perfil.agregarCertificacion(item);
        }

        VerificacionConadis verificacion = conadisDao.buscarPorUsuario(idUsuario);
        if (verificacion != null && verificacion.isRevisionRrhh() && "APROBADA".equals(verificacion.getEstado())) {
            perfil.setDatosConadis(verificacion);
        }
        return perfil;
    }

    public ArchivoCv obtenerCvPorUsuario(int idUsuario) throws SQLException {
        String sql = "SELECT cv_archivo, cv_nombre FROM perfiles_postulantes WHERE id_usuario = ?";
        try (Connection cn = obtenerConexion();
             PreparedStatement ps = cn.prepareStatement(sql)) {
            ps.setInt(1, idUsuario);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                return new ArchivoCv(rs.getString(1), rs.getString(2));
            }
        }
    }

    public String obtenerFotoPorUsuario(int idUsuario) throws SQLException {
        String sql = "SELECT foto_url FROM perfiles_postulantes WHERE id_usuario = ?";
        try (Connection cn = obtenerConexion();
             PreparedStatement ps = cn.prepareStatement(sql)) {
            ps.setInt(1, idUsuario);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getString(1) : null;
            }
        }
    }

    // ==================== UPDATE ====================

    public void guardarResumen(PerfilPostulante perfil) throws SQLException {
        if (perfil == null) {
            throw new IllegalArgumentException("Completa los datos del perfil.");
        }
        validarTexto(perfil.getNombre(), 170, "nombre");
        validarTexto(perfil.getTelefono(), 20, "telefono");
        validarTexto(perfil.getTitular(), 160, "titular");
        validarTexto(perfil.getUbicacion(), 120, "ubicacion");
        validarTexto(perfil.getAcercaDe(), 5000, "presentacion");
        validarTexto(perfil.getHabilidades(), 1000, "habilidades");
        validarOpcional(perfil.getAdaptacionRequerida(), 1000, "adaptaciones");

        ejecutarEnTransaccionVoid(cn -> {
            String sqlGuardia = "SELECT u.nombre, "
                    + "EXISTS(SELECT 1 FROM verificaciones_conadis v WHERE v.id_usuario = u.id_usuario AND v.revision_rrhh = 1 AND v.estado = 'APROBADA') AS bloqueado "
                    + "FROM usuarios u WHERE u.id_usuario = ? FOR UPDATE";
            try (PreparedStatement guardia = cn.prepareStatement(sqlGuardia)) {
                guardia.setInt(1, perfil.getIdUsuario());
                try (ResultSet rs = guardia.executeQuery()) {
                    if (!rs.next()) {
                        throw new IllegalArgumentException("Perfil no disponible.");
                    }
                    if (rs.getBoolean(2) && !perfil.getNombre().equals(rs.getString(1))) {
                        throw new IllegalArgumentException("El nombre validado por RRHH no puede modificarse.");
                    }
                }
            }

            try (PreparedStatement ps = cn.prepareStatement(
                    "UPDATE usuarios SET nombre = ? WHERE id_usuario = ? AND rol = 'POSTULANTE'")) {
                asignarParametros(ps, perfil.getNombre(), perfil.getIdUsuario());
                if (ps.executeUpdate() != 1) {
                    throw new IllegalArgumentException("Perfil no disponible.");
                }
            }

            String sqlPerfil = "INSERT INTO perfiles_postulantes"
                    + "(id_usuario, telefono, habilidades, adaptacion_requerida, titular, ubicacion, acerca_de) "
                    + "VALUES(?, ?, ?, ?, ?, ?, ?) "
                    + "ON DUPLICATE KEY UPDATE "
                    + "telefono = VALUES(telefono), habilidades = VALUES(habilidades), "
                    + "adaptacion_requerida = VALUES(adaptacion_requerida), titular = VALUES(titular), "
                    + "ubicacion = VALUES(ubicacion), acerca_de = VALUES(acerca_de)";
            try (PreparedStatement ps = cn.prepareStatement(sqlPerfil)) {
                asignarParametros(ps,
                        perfil.getIdUsuario(),
                        perfil.getTelefono(),
                        perfil.getHabilidades(),
                        perfil.getAdaptacionRequerida(),
                        perfil.getTitular(),
                        perfil.getUbicacion(),
                        perfil.getAcercaDe());
                ps.executeUpdate();
            }
        });
    }

    public void guardarCv(int idUsuario, String nombre, String archivo) throws SQLException {
        String sql = "INSERT INTO perfiles_postulantes(id_usuario, cv_nombre, cv_archivo, cv_actualizado) "
                + "VALUES(?, ?, ?, NOW()) "
                + "ON DUPLICATE KEY UPDATE cv_nombre = VALUES(cv_nombre), cv_archivo = VALUES(cv_archivo), cv_actualizado = NOW()";
        try (Connection cn = obtenerConexion();
             PreparedStatement ps = cn.prepareStatement(sql)) {
            asignarParametros(ps, idUsuario, nombre, archivo);
            ps.executeUpdate();
        }
    }

    public void guardarFoto(int idUsuario, String archivo) throws SQLException {
        String sql = "INSERT INTO perfiles_postulantes(id_usuario, foto_url) "
                + "VALUES(?, ?) "
                + "ON DUPLICATE KEY UPDATE foto_url = VALUES(foto_url)";
        try (Connection cn = obtenerConexion();
             PreparedStatement ps = cn.prepareStatement(sql)) {
            asignarParametros(ps, idUsuario, archivo);
            ps.executeUpdate();
        }
    }

    // ==================== MAPPER ====================

    @Override
    protected PerfilPostulante mapear(ResultSet rs) throws SQLException {
        PerfilPostulante p = new PerfilPostulante();
        p.setIdUsuario(rs.getInt("id_usuario"));
        p.setNombre(rs.getString("nombre"));
        p.setCorreo(rs.getString("correo"));
        p.setTelefono(rs.getString("telefono"));
        p.setHabilidades(rs.getString("habilidades"));
        p.setAdaptacionRequerida(rs.getString("adaptacion_requerida"));
        p.setTitular(rs.getString("titular"));
        p.setUbicacion(rs.getString("ubicacion"));
        p.setAcercaDe(rs.getString("acerca_de"));
        p.setFotoUrl(rs.getString("foto_url"));
        p.setCvNombre(rs.getString("cv_nombre"));
        p.setCvArchivo(rs.getString("cv_archivo"));
        return p;
    }

    private void validarTexto(String valor, int max, String campo) {
        if (valor == null || valor.trim().isEmpty() || valor.length() > max) {
            throw new IllegalArgumentException("Revisa el campo " + campo + ".");
        }
    }

    private void validarOpcional(String valor, int max, String campo) {
        if (valor != null && valor.length() > max) {
            throw new IllegalArgumentException("Revisa el campo " + campo + ".");
        }
    }
}
