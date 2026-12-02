package com.incluyelab.security;

import com.incluyelab.service.Configuracion;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.servlet.http.HttpServletRequest;

/**
 * Control en memoria de frecuencia y espera progresiva por IP y cuenta.
 * Mitiga bloqueo DoS sobre cuentas ajenas, fuerza bruta, enumeración de usuarios
 * y envío masivo de spam en formularios públicos como /soporte.
 */
public final class RateLimiter {

    private static final int MAX_ENTRADAS = 2000;

    // Espera progresiva por par (IP + correo): 3° fallo = 30s, 4° = 2m, 5° = 5m, 6°+ = 15m.
    private static final long[] BACKOFF_LOGIN_MS = {
        30_000L,
        120_000L,
        300_000L,
        900_000L
    };
    private static final long EXPIRACION_LOGIN_MS = 30L * 60L * 1000L;

    // Límite global por IP para frenar ataques distribuidos contra múltiples correos.
    private static final int MAX_FALLOS_LOGIN_IP = 20;
    private static final long VENTANA_LOGIN_IP_MS = 15L * 60L * 1000L;

    // Límite para reportes públicos en /soporte: máximo 3 cada 15 min y 30 s entre envíos.
    private static final int MAX_REPORTES_SOPORTE = 3;
    private static final long VENTANA_SOPORTE_MS = 15L * 60L * 1000L;
    private static final long COOLDOWN_SOPORTE_MS = 30_000L;

    private static final ConcurrentHashMap<String, EstadoLogin> LOGIN_POR_IP_CORREO = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, Deque<Long>> FALLOS_LOGIN_IP = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, Deque<Long>> REPORTES_SOPORTE_IP = new ConcurrentHashMap<>();

    private RateLimiter() {
    }

    public static String extraerIp(HttpServletRequest req) {
        if (req == null || req.getRemoteAddr() == null || req.getRemoteAddr().trim().isEmpty()) {
            return "desconocida";
        }
        return req.getRemoteAddr().trim();
    }

    /**
     * Devuelve los segundos que debe esperar la combinación (IP, correo) antes de intentar
     * autenticarse nuevamente (0 si está permitido).
     */
    public static long segundosEsperaLogin(String ip, String correo) {
        long ahora = System.currentTimeMillis();
        long esperaIp = esperaVentana(FALLOS_LOGIN_IP, normalizarIp(ip), MAX_FALLOS_LOGIN_IP, VENTANA_LOGIN_IP_MS, 0L, ahora);
        long esperaPar = 0L;
        String clave = clavePar(ip, correo);
        EstadoLogin estado = LOGIN_POR_IP_CORREO.get(clave);
        if (estado != null) {
            synchronized (estado) {
                if (ahora - estado.ultimoFalloMs > EXPIRACION_LOGIN_MS) {
                    LOGIN_POR_IP_CORREO.remove(clave, estado);
                } else if (estado.bloqueadoHastaMs > ahora) {
                    esperaPar = (estado.bloqueadoHastaMs - ahora + 999L) / 1000L;
                }
            }
        }
        return Math.max(esperaIp, esperaPar);
    }

    /**
     * Registra un fallo de login para (IP, correo) sin distinguir si la cuenta existe,
     * y devuelve los segundos de espera progresiva aplicados (0 si aún no corresponde esperar).
     */
    public static long registrarFalloLogin(String ip, String correo) {
        long ahora = System.currentTimeMillis();
        limpiarSiExcede(LOGIN_POR_IP_CORREO, ahora);
        limpiarVentanasSiExcede(FALLOS_LOGIN_IP, VENTANA_LOGIN_IP_MS, ahora);

        String ipLimpia = normalizarIp(ip);
        Deque<Long> ventanaIp = FALLOS_LOGIN_IP.computeIfAbsent(ipLimpia, k -> new ArrayDeque<>());
        long esperaIp = 0L;
        synchronized (ventanaIp) {
            depurar(ventanaIp, VENTANA_LOGIN_IP_MS, ahora);
            ventanaIp.addLast(ahora);
            if (ventanaIp.size() >= MAX_FALLOS_LOGIN_IP) {
                long restante = VENTANA_LOGIN_IP_MS - (ahora - ventanaIp.peekFirst());
                esperaIp = Math.max(1L, (restante + 999L) / 1000L);
            }
        }

        String clave = clavePar(ipLimpia, correo);
        EstadoLogin estado = LOGIN_POR_IP_CORREO.computeIfAbsent(clave, k -> new EstadoLogin());
        long esperaPar = 0L;
        synchronized (estado) {
            if (ahora - estado.ultimoFalloMs > EXPIRACION_LOGIN_MS) {
                estado.fallos = 0;
                estado.bloqueadoHastaMs = 0L;
            }
            estado.fallos++;
            estado.ultimoFalloMs = ahora;
            int maxIntentos = Math.max(1, Configuracion.getInt(Configuracion.LOGIN_MAX_INTENTOS, 3));
            if (estado.fallos >= maxIntentos) {
                int idx = Math.min(estado.fallos - maxIntentos, BACKOFF_LOGIN_MS.length - 1);
                long duracionMs = BACKOFF_LOGIN_MS[idx];
                estado.bloqueadoHastaMs = ahora + duracionMs;
                esperaPar = (duracionMs + 999L) / 1000L;
            }
        }
        return Math.max(esperaIp, esperaPar);
    }

    /** Limpia el contador progresivo del par (IP, correo) tras un acceso exitoso. */
    public static void limpiarLogin(String ip, String correo) {
        LOGIN_POR_IP_CORREO.remove(clavePar(ip, correo));
    }

    /**
     * Comprueba y registra un envío al formulario público /soporte.
     * Devuelve 0 si se permite el envío, o los segundos que el visitante debe esperar si excedió el límite.
     */
    public static long verificarYRegistrarReporteSoporte(String ip) {
        long ahora = System.currentTimeMillis();
        limpiarVentanasSiExcede(REPORTES_SOPORTE_IP, VENTANA_SOPORTE_MS, ahora);
        String ipLimpia = normalizarIp(ip);
        Deque<Long> ventana = REPORTES_SOPORTE_IP.computeIfAbsent(ipLimpia, k -> new ArrayDeque<>());
        synchronized (ventana) {
            depurar(ventana, VENTANA_SOPORTE_MS, ahora);
            if (!ventana.isEmpty()) {
                long desdeUltimo = ahora - ventana.peekLast();
                if (desdeUltimo < COOLDOWN_SOPORTE_MS) {
                    return Math.max(1L, (COOLDOWN_SOPORTE_MS - desdeUltimo + 999L) / 1000L);
                }
            }
            if (ventana.size() >= MAX_REPORTES_SOPORTE) {
                long restante = VENTANA_SOPORTE_MS - (ahora - ventana.peekFirst());
                return Math.max(1L, (restante + 999L) / 1000L);
            }
            ventana.addLast(ahora);
            return 0L;
        }
    }

    public static String formatearEspera(long segundos) {
        long s = Math.max(1L, segundos);
        if (s < 60L) {
            return s + (s == 1L ? " segundo" : " segundos");
        }
        long minutos = (s + 59L) / 60L;
        return minutos + (minutos == 1L ? " minuto" : " minutos");
    }

    /** Utilizado únicamente en pruebas unitarias para aislar estado entre casos. */
    public static void reiniciarParaPruebas() {
        LOGIN_POR_IP_CORREO.clear();
        FALLOS_LOGIN_IP.clear();
        REPORTES_SOPORTE_IP.clear();
    }

    private static long esperaVentana(
            ConcurrentHashMap<String, Deque<Long>> mapa,
            String clave,
            int maxEventos,
            long ventanaMs,
            long cooldownMs,
            long ahora) {
        Deque<Long> ventana = mapa.get(clave);
        if (ventana == null) {
            return 0L;
        }
        synchronized (ventana) {
            depurar(ventana, ventanaMs, ahora);
            if (cooldownMs > 0 && !ventana.isEmpty()) {
                long desdeUltimo = ahora - ventana.peekLast();
                if (desdeUltimo < cooldownMs) {
                    return Math.max(1L, (cooldownMs - desdeUltimo + 999L) / 1000L);
                }
            }
            if (ventana.size() >= maxEventos) {
                long restante = ventanaMs - (ahora - ventana.peekFirst());
                return Math.max(1L, (restante + 999L) / 1000L);
            }
            return 0L;
        }
    }

    private static void depurar(Deque<Long> ventana, long ventanaMs, long ahora) {
        while (!ventana.isEmpty() && ahora - ventana.peekFirst() >= ventanaMs) {
            ventana.pollFirst();
        }
    }

    private static void limpiarSiExcede(ConcurrentHashMap<String, EstadoLogin> mapa, long ahora) {
        if (mapa.size() <= MAX_ENTRADAS) {
            return;
        }
        for (Map.Entry<String, EstadoLogin> entry : mapa.entrySet()) {
            EstadoLogin e = entry.getValue();
            synchronized (e) {
                if (ahora - e.ultimoFalloMs > EXPIRACION_LOGIN_MS) {
                    mapa.remove(entry.getKey(), e);
                }
            }
        }
    }

    private static void limpiarVentanasSiExcede(
            ConcurrentHashMap<String, Deque<Long>> mapa, long ventanaMs, long ahora) {
        if (mapa.size() <= MAX_ENTRADAS) {
            return;
        }
        for (Map.Entry<String, Deque<Long>> entry : mapa.entrySet()) {
            Deque<Long> d = entry.getValue();
            synchronized (d) {
                depurar(d, ventanaMs, ahora);
                if (d.isEmpty()) {
                    mapa.remove(entry.getKey(), d);
                }
            }
        }
    }

    private static String normalizarIp(String ip) {
        return ip == null || ip.trim().isEmpty() ? "desconocida" : ip.trim();
    }

    private static String clavePar(String ip, String correo) {
        String c = correo == null ? "" : correo.trim().toLowerCase();
        return normalizarIp(ip) + "|" + c;
    }

    private static final class EstadoLogin {
        int fallos;
        long ultimoFalloMs;
        long bloqueadoHastaMs;
    }
}
