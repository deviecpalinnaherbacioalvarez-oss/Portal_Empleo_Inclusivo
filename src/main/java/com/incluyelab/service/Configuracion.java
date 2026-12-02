package com.incluyelab.service;

import com.incluyelab.dao.DAOFactory;
import com.incluyelab.model.ConfiguracionSistema;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Servicio centralizado con caché en memoria para los parámetros de {@code configuracion_sistema}.
 * Se recarga inmediatamente cuando el Administrador guarda cambios y devuelve de forma segura
 * los valores por defecto si la base de datos no está disponible.
 */
public final class Configuracion {

    public static final String LOGIN_MAX_INTENTOS = "login.max_intentos";
    public static final String LOGIN_MINUTOS_BLOQUEO = "login.minutos_bloqueo";
    public static final String OTP_MINUTOS_VIGENCIA = "otp.minutos_vigencia";
    public static final String OTP_MAX_INTENTOS = "otp.max_intentos";
    public static final String SESION_MINUTOS_INACTIVIDAD = "sesion.minutos_inactividad";
    public static final String CLAVE_TEMPORAL_MINUTOS_VIGENCIA = "clave_temporal.minutos_vigencia";
    public static final String PORTAL_NOMBRE = "portal.nombre";
    public static final String PORTAL_CORREO_CONTACTO = "portal.correo_contacto";
    public static final String REGISTRO_EMPRESAS_ABIERTO = "portal.registro_empresas_abierto";
    public static final String REGISTRO_POSTULANTES_ABIERTO = "portal.registro_postulantes_abierto";

    private static final long REINTENTO_ERROR_MS = 10_000L;
    private static volatile Map<String, String> cache;
    private static volatile long ultimoFalloCargaMs;

    private Configuracion() {
    }

    public static int getInt(String clave, int valorPorDefecto) {
        String valor = obtenerValor(clave);
        if (valor == null) {
            return valorPorDefecto;
        }
        try {
            return Integer.parseInt(valor.trim());
        } catch (NumberFormatException ex) {
            return valorPorDefecto;
        }
    }

    public static boolean getBoolean(String clave, boolean valorPorDefecto) {
        String valor = obtenerValor(clave);
        if (valor == null) {
            return valorPorDefecto;
        }
        String limpio = valor.trim().toLowerCase();
        if ("true".equals(limpio)) {
            return true;
        }
        if ("false".equals(limpio)) {
            return false;
        }
        return valorPorDefecto;
    }

    public static String getString(String clave, String valorPorDefecto) {
        String valor = obtenerValor(clave);
        return (valor == null || valor.trim().isEmpty()) ? valorPorDefecto : valor.trim();
    }

    /** Recarga todos los parámetros desde MySQL en la caché en memoria. */
    public static synchronized void recargar() {
        try {
            List<ConfiguracionSistema> lista = DAOFactory.configuracion().listarTodos();
            Map<String, String> nuevo = new HashMap<>();
            for (ConfiguracionSistema item : lista) {
                if (item.getClave() != null && !item.getClave().isEmpty()) {
                    nuevo.put(item.getClave(), item.getValor());
                }
            }
            cache = Collections.unmodifiableMap(nuevo);
            ultimoFalloCargaMs = 0L;
        } catch (Exception ex) {
            ultimoFalloCargaMs = System.currentTimeMillis();
            if (cache == null) {
                cache = Collections.emptyMap();
            }
        }
    }

    /** Invalida la caché para forzar una nueva lectura de BD en el próximo acceso. */
    public static synchronized void invalidar() {
        cache = null;
        ultimoFalloCargaMs = 0L;
    }

    private static String obtenerValor(String clave) {
        if (clave == null || clave.trim().isEmpty()) {
            return null;
        }
        Map<String, String> actual = cache;
        if (actual == null || (actual.isEmpty() && ultimoFalloCargaMs > 0
                && System.currentTimeMillis() - ultimoFalloCargaMs > REINTENTO_ERROR_MS)) {
            recargar();
            actual = cache;
        }
        return actual == null ? null : actual.get(clave.trim());
    }
}
