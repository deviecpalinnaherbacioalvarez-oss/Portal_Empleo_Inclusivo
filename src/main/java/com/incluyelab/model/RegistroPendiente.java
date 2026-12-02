package com.incluyelab.model;

import java.io.Serializable;

/**
 * Estado temporal almacenado en {@code HttpSession} durante el registro por pasos:
 * Paso 1 (datos de acceso) -> Paso 2 (verificación OTP de correo) -> Paso 3 (CONADIS y alta definitiva).
 */
public class RegistroPendiente implements Serializable {
    private static final long serialVersionUID = 1L;

    public static final int MAX_INTENTOS_OTP = 5;
    public static final int COOLDOWN_REENVIO_SEGUNDOS = 60;

    private String rol;
    private String nombre;
    private String correo;
    private String passwordHash;
    private String ofertaId;
    /** RUC de la empresa (solo cuentas EMPRESA); se guarda al crear la ficha tras verificar el correo. */
    private String ruc;
    private String otpHash;
    private long otpExpiraMillis;
    private long otpUltimoEnvioMillis;
    private int otpIntentos;
    private boolean correoVerificado;

    public String getRol() { return rol; }
    public void setRol(String rol) { this.rol = rol; }
    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }
    public String getCorreo() { return correo; }
    public void setCorreo(String correo) { this.correo = correo; }
    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
    public String getOfertaId() { return ofertaId; }
    public void setOfertaId(String ofertaId) { this.ofertaId = ofertaId; }
    public String getRuc() { return ruc; }
    public void setRuc(String ruc) { this.ruc = ruc; }
    public String getOtpHash() { return otpHash; }
    public void setOtpHash(String otpHash) { this.otpHash = otpHash; }
    public long getOtpExpiraMillis() { return otpExpiraMillis; }
    public void setOtpExpiraMillis(long otpExpiraMillis) { this.otpExpiraMillis = otpExpiraMillis; }
    public long getOtpUltimoEnvioMillis() { return otpUltimoEnvioMillis; }
    public void setOtpUltimoEnvioMillis(long otpUltimoEnvioMillis) { this.otpUltimoEnvioMillis = otpUltimoEnvioMillis; }
    public int getOtpIntentos() { return otpIntentos; }
    public void setOtpIntentos(int otpIntentos) { this.otpIntentos = otpIntentos; }
    public boolean isCorreoVerificado() { return correoVerificado; }
    public void setCorreoVerificado(boolean correoVerificado) { this.correoVerificado = correoVerificado; }

    public void registrarNuevoOtp(String nuevoOtpHash, int minutosVigencia) {
        long ahora = System.currentTimeMillis();
        this.otpHash = nuevoOtpHash;
        this.otpExpiraMillis = ahora + Math.max(1, minutosVigencia) * 60_000L;
        this.otpUltimoEnvioMillis = ahora;
        this.otpIntentos = 0;
    }

    public int incrementarIntentos() {
        this.otpIntentos++;
        return this.otpIntentos;
    }

    public boolean isExpirado() {
        return System.currentTimeMillis() > otpExpiraMillis;
    }

    public int segundosRestantesExpiracion() {
        long diff = otpExpiraMillis - System.currentTimeMillis();
        return diff <= 0 ? 0 : (int) ((diff + 999L) / 1000L);
    }

    public int segundosParaReenvio() {
        long transcurrido = (System.currentTimeMillis() - otpUltimoEnvioMillis) / 1000L;
        long restante = COOLDOWN_REENVIO_SEGUNDOS - transcurrido;
        return restante > 0 ? (int) restante : 0;
    }
}
