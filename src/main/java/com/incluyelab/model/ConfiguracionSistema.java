package com.incluyelab.model;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Parámetro configurable del sistema almacenado en {@code configuracion_sistema}.
 */
public class ConfiguracionSistema implements Serializable {
    private static final long serialVersionUID = 1L;
    private static final DateTimeFormatter FORMATO_FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private int idConfig;
    private String clave;
    private String valor;
    private String tipo;
    private String descripcion;
    private Integer valorMinimo;
    private Integer valorMaximo;
    private LocalDateTime fechaActualizacion;
    private Integer idActualizadoPor;
    private String nombreActualizadoPor;

    public int getIdConfig() { return idConfig; }
    public void setIdConfig(int idConfig) { this.idConfig = idConfig; }

    public String getClave() { return clave == null ? "" : clave; }
    public void setClave(String clave) { this.clave = clave; }

    public String getValor() { return valor == null ? "" : valor; }
    public void setValor(String valor) { this.valor = valor; }

    public String getTipo() { return tipo == null ? "TEXTO" : tipo; }
    public void setTipo(String tipo) { this.tipo = tipo; }

    public String getDescripcion() { return descripcion == null ? "" : descripcion; }
    public void setDescripcion(String descripcion) { this.descripcion = descripcion; }

    public Integer getValorMinimo() { return valorMinimo; }
    public void setValorMinimo(Integer valorMinimo) { this.valorMinimo = valorMinimo; }

    public Integer getValorMaximo() { return valorMaximo; }
    public void setValorMaximo(Integer valorMaximo) { this.valorMaximo = valorMaximo; }

    public LocalDateTime getFechaActualizacion() { return fechaActualizacion; }
    public void setFechaActualizacion(LocalDateTime fechaActualizacion) { this.fechaActualizacion = fechaActualizacion; }

    public Integer getIdActualizadoPor() { return idActualizadoPor; }
    public void setIdActualizadoPor(Integer idActualizadoPor) { this.idActualizadoPor = idActualizadoPor; }

    public String getNombreActualizadoPor() { return nombreActualizadoPor == null ? "" : nombreActualizadoPor; }
    public void setNombreActualizadoPor(String nombreActualizadoPor) { this.nombreActualizadoPor = nombreActualizadoPor; }

    public boolean isBooleano() {
        return "BOOLEANO".equals(getTipo());
    }

    public boolean isEntero() {
        return "ENTERO".equals(getTipo());
    }

    public boolean isValorVerdadero() {
        return "true".equalsIgnoreCase(getValor().trim());
    }

    public String getValorVisible() {
        if (isBooleano()) {
            return isValorVerdadero() ? "Sí" : "No";
        }
        return getValor();
    }

    public String getRangoTexto() {
        if (isEntero() && (valorMinimo != null || valorMaximo != null)) {
            String min = valorMinimo == null ? "—" : String.valueOf(valorMinimo);
            String max = valorMaximo == null ? "—" : String.valueOf(valorMaximo);
            return min + " – " + max;
        }
        if (isBooleano()) {
            return "Sí / No";
        }
        return "Texto (máx. 255)";
    }

    public String getFechaActualizacionTexto() {
        return fechaActualizacion == null ? "—" : fechaActualizacion.format(FORMATO_FECHA);
    }
}
