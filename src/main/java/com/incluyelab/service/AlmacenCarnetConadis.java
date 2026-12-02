package com.incluyelab.service;

import com.incluyelab.model.VerificacionConadis;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import javax.imageio.ImageIO;
import javax.servlet.ServletContext;
import javax.servlet.http.Part;

public final class AlmacenCarnetConadis {
    public static final long MAX_BYTES = 5L * 1024 * 1024;
    private static final Set<String> TIPOS = new HashSet<>(Arrays.asList("image/jpeg", "image/png"));

    private AlmacenCarnetConadis() { }

    public static String guardar(Part parte) throws IOException {
        if (parte == null || parte.getSize() == 0) throw new IllegalArgumentException("Debes adjuntar una fotografía legible del carnet CONADIS.");
        if (parte.getSize() > MAX_BYTES) throw new IllegalArgumentException("La fotografía no debe superar los 5 MB.");
        String tipo = parte.getContentType() == null ? "" : parte.getContentType().toLowerCase();
        if (!TIPOS.contains(tipo)) throw new IllegalArgumentException("La fotografía debe estar en formato JPG, JPEG o PNG.");

        BufferedImage origen;
        try (InputStream in = parte.getInputStream()) {
            origen = ImagenSegura.leerValidandoDimensiones(
                    in, 200, 200, 8000, 8000, 40_000_000L,
                    "El archivo no contiene una imagen JPG o PNG válida.",
                    "La fotografía debe ser legible, tener al menos 200x200 píxeles y un tamaño de imagen razonable.");
        }

        BufferedImage limpia = new BufferedImage(origen.getWidth(), origen.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = limpia.createGraphics();
        try {
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, limpia.getWidth(), limpia.getHeight());
            g.drawImage(origen, 0, 0, null);
        } finally { g.dispose(); }

        Path directorio = directorio();
        Files.createDirectories(directorio);
        String nombre = UUID.randomUUID().toString() + ".jpg";
        Path destino = resolver(nombre);
        if (!ImageIO.write(limpia, "jpg", destino.toFile())) throw new IOException("No se pudo procesar la fotografía del carnet.");
        return nombre;
    }

    public static Path resolver(String nombreInterno) {
        if (nombreInterno == null || !nombreInterno.matches("[a-f0-9-]{36}\\.jpg")) throw new IllegalArgumentException("Referencia de imagen no válida.");
        Path base = directorio();
        Path archivo = base.resolve(nombreInterno).normalize();
        if (!archivo.startsWith(base)) throw new IllegalArgumentException("Referencia de imagen no válida.");
        return archivo;
    }

    public static Path resolverLectura(String nombreInterno) {
        if (nombreInterno != null && nombreInterno.matches("[a-f0-9-]{36}\\.jpg")) return resolver(nombreInterno);
        if (nombreInterno == null || !nombreInterno.matches("conadis(?:-reg)?-[a-zA-Z0-9-]+\\.jpg")) throw new IllegalArgumentException("Referencia de imagen no válida.");
        Path legado=Paths.get(System.getProperty("user.home"),"IncluyeLab","conadis").toAbsolutePath().normalize();
        Path archivo=legado.resolve(nombreInterno).normalize();
        if(!archivo.startsWith(legado))throw new IllegalArgumentException("Referencia de imagen no válida.");
        return archivo;
    }

    /** Devuelve la ruta interna en /WEB-INF/demo/ si la referencia demo es válida, o null en caso contrario. */
    public static String resolverRutaDemo(String archivo) {
        if (archivo == null) {
            return null;
        }
        String limpio = archivo.trim();
        if (!limpio.startsWith("demo:")) {
            return null;
        }
        String nombre = limpio.substring("demo:".length());
        if (!nombre.matches("conadis-[a-z0-9-]+\\.(png|jpg)")) {
            return null;
        }
        return "/WEB-INF/demo/" + nombre;
    }

    /** Devuelve la ruta legible en disco si existe el archivo regular del carnet, o null si falta o es inválida. */
    public static Path resolverLecturaDisponible(String archivo) {
        if (archivo == null) {
            return null;
        }
        String limpio = archivo.trim();
        if (limpio.isEmpty() || limpio.startsWith("demo:")) {
            return null;
        }
        try {
            Path file = resolverLectura(limpio);
            return Files.isRegularFile(file) ? file : null;
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    /** Indica si la fotografía del carnet CONADIS está realmente disponible en el servidor o en /WEB-INF/demo/. */
    public static boolean estaDisponible(String archivo, ServletContext context) {
        if (archivo == null) {
            return false;
        }
        String limpio = archivo.trim();
        if (limpio.isEmpty()) {
            return false;
        }
        if (limpio.startsWith("demo:")) {
            String rutaDemo = resolverRutaDemo(limpio);
            if (rutaDemo == null || context == null) {
                return false;
            }
            try (InputStream in = context.getResourceAsStream(rutaDemo)) {
                return in != null;
            } catch (IOException ex) {
                return false;
            }
        }
        return resolverLecturaDisponible(limpio) != null;
    }

    /** Sobrecarga conveniente para validar la disponibilidad de la imagen de una verificación CONADIS. */
    public static boolean estaDisponible(VerificacionConadis verificacion, ServletContext context) {
        return verificacion != null && estaDisponible(verificacion.getCarnetArchivo(), context);
    }

    public static void eliminarSiExiste(String nombreInterno) {
        if (nombreInterno == null) return;
        try { Files.deleteIfExists(resolver(nombreInterno)); } catch (Exception ignored) { }
    }

    private static Path directorio() {
        return Paths.get(System.getProperty("user.home"), "IncluyeLab", "privado", "conadis").toAbsolutePath().normalize();
    }
}
