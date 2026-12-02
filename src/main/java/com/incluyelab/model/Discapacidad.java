package com.incluyelab.model;

import java.io.Serializable;

/**
 * Elemento del catálogo oficial de discapacidades ({@code discapacidades}).
 */
public class Discapacidad implements Serializable {
    private static final long serialVersionUID = 1L;

    private int idDiscapacidad;
    private String codigo;
    private String nombre;
    private int totalUsos;

    public int getIdDiscapacidad() { return idDiscapacidad; }
    public void setIdDiscapacidad(int idDiscapacidad) { this.idDiscapacidad = idDiscapacidad; }

    public String getCodigo() { return codigo == null ? "" : codigo; }
    public void setCodigo(String codigo) { this.codigo = codigo; }

    public String getNombre() { return nombre == null ? "" : nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }

    public int getTotalUsos() { return totalUsos; }
    public void setTotalUsos(int totalUsos) { this.totalUsos = totalUsos; }
}
