package com.incluyelab.service;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.Iterator;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

/**
 * Lectura segura de imágenes JPG/PNG que valida formato y dimensiones reales
 * directamente desde los metadatos con {@link ImageReader} ANTES de decodificar
 * los píxeles, evitando ataques de agotamiento de memoria (decompression bombs).
 */
public final class ImagenSegura {

    private ImagenSegura() {
    }

    public static BufferedImage leerValidandoDimensiones(
            InputStream in,
            int minAncho,
            int minAlto,
            int maxAncho,
            int maxAlto,
            long maxPixeles,
            String mensajeFormatoInvalido,
            String mensajeDimensiones) throws IOException {
        try (ImageInputStream iis = ImageIO.createImageInputStream(in)) {
            if (iis == null) {
                throw new IllegalArgumentException(mensajeFormatoInvalido);
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(iis);
            if (!readers.hasNext()) {
                throw new IllegalArgumentException(mensajeFormatoInvalido);
            }
            ImageReader reader = readers.next();
            try {
                String formato = reader.getFormatName();
                if (formato == null || !("jpeg".equalsIgnoreCase(formato)
                        || "jpg".equalsIgnoreCase(formato)
                        || "png".equalsIgnoreCase(formato))) {
                    throw new IllegalArgumentException(mensajeFormatoInvalido);
                }
                reader.setInput(iis, true, true);
                int ancho = reader.getWidth(0);
                int alto = reader.getHeight(0);
                long pixeles = (long) ancho * (long) alto;
                if (ancho < minAncho || alto < minAlto
                        || ancho > maxAncho || alto > maxAlto
                        || pixeles <= 0 || pixeles > maxPixeles) {
                    throw new IllegalArgumentException(mensajeDimensiones);
                }
                BufferedImage imagen = reader.read(0);
                if (imagen == null) {
                    throw new IllegalArgumentException(mensajeFormatoInvalido);
                }
                return imagen;
            } finally {
                reader.dispose();
            }
        }
    }
}
