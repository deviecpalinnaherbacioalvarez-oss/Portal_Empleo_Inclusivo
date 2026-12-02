package com.incluyelab.service;

import com.incluyelab.dao.CodigoOtpDAO;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Properties;
import java.util.Set;
import javax.mail.Authenticator;
import javax.mail.Message;
import javax.mail.PasswordAuthentication;
import javax.mail.Session;
import javax.mail.Transport;
import javax.mail.internet.InternetAddress;
import javax.mail.internet.MimeMessage;

/**
 * Servicio de entrega de códigos OTP reales sin exponer secretos en código ni en interfaz.
 * Prioriza Brevo API REST (HTTPS puerto 443) mediante {@code BREVO_API_KEY} y {@code BREVO_SENDER_EMAIL},
 * manteniendo respaldo SMTP opcional (p. ej., Mailpit local) si no se configura API Key.
 */
public final class CorreoOtpService {

    private static final String BREVO_ENDPOINT_DEFAULT = "https://api.brevo.com/v3/smtp/email";
    private static final Duration HTTP_TIMEOUT = Duration.ofSeconds(10);
    private static final HttpClient HTTP_CLIENT = HttpClient.newBuilder()
            .connectTimeout(HTTP_TIMEOUT)
            .build();

    private static final Set<String> CUENTAS_DEMO_SEMILLA = new HashSet<>(Arrays.asList(
            "admin@incluyelab.pe",
            "empresa@incluyelab.pe",
            "sofia@correo.com",
            "luis@correo.com",
            "talento@bcp.com.pe",
            "empleos@interbank.pe",
            "personas@alicorp.com.pe",
            "inclusion@rimac.com",
            "talento@entel.pe",
            "empleos@sodimac.com.pe",
            "trabaja@inkafarma.pe",
            "talento@yape.com.pe",
            "marco.salcedo@incluyelab.com",
            "daniel.advincula@incluyelab.com"
    ));

    private static final SecureRandom RANDOM = new SecureRandom();
    private static volatile Properties archivoMail;
    private static volatile long mailLastModified = Long.MIN_VALUE;
    private static volatile long dbLastModified = Long.MIN_VALUE;

    /** Genera un código numérico aleatorio de 6 dígitos (100000-999999). */
    public static String generarCodigo6Digitos() {
        return String.valueOf(100000 + RANDOM.nextInt(900000));
    }

    /** Enmascara el correo para mostrarlo de forma segura en la pantalla OTP. */
    public static String enmascararCorreo(String correo) {
        if (correo == null || !correo.contains("@")) {
            return "tu correo";
        }
        String[] partes = correo.trim().split("@", 2);
        String nombre = partes[0];
        String dominio = partes[1];
        if (nombre.isEmpty()) {
            return "***@" + dominio;
        }
        if (nombre.length() <= 2) {
            return nombre.charAt(0) + "***@" + dominio;
        }
        return nombre.charAt(0) + "***" + nombre.charAt(nombre.length() - 1) + "@" + dominio;
    }

    public void enviar(String destino, String codigo) {
        int minutos = Math.max(1, Configuracion.getInt(
                Configuracion.OTP_MINUTOS_VIGENCIA, CodigoOtpDAO.MINUTOS_EXPIRACION));
        enviar(destino, codigo, CodigoOtpDAO.TIPO_VERIFICACION_CORREO, minutos);
    }

    public void enviar(String destino, String codigo, String tipo, int minutosVigencia) {
        if (destino == null || destino.trim().isEmpty()) {
            throw new IllegalArgumentException("El correo de destino no es válido.");
        }
        String correoDestino = destino.trim();
        boolean esAcceso2fa = CodigoOtpDAO.TIPO_ACCESO_2FA.equalsIgnoreCase(tipo);

        String asunto = esAcceso2fa
                ? "Código de acceso en dos pasos (2FA) · IncluyeLab"
                : "Código de verificación de cuenta · IncluyeLab";
        String titulo = esAcceso2fa
                ? "Verificación en dos pasos para iniciar sesión"
                : "Confirma tu correo electrónico";
        String descripcion = esAcceso2fa
                ? "Usa este código numérico de 6 dígitos para completar tu inicio de sesión en IncluyeLab."
                : "Usa este código numérico de 6 dígitos para verificar tu cuenta en IncluyeLab.";

        String textoPlano = titulo + "\n\n"
                + descripcion + "\n\n"
                + "Tu código es: " + codigo + "\n"
                + "Vence en " + minutosVigencia + " minutos y solo puede utilizarse una vez.\n\n"
                + "Si no realizaste esta solicitud, ignora este mensaje.";

        String html = "<div style=\"font-family:Segoe UI,Arial,sans-serif;max-width:520px;margin:0 auto;padding:24px;border:1px solid #d7e3e6;border-radius:12px;color:#12252a;\">"
                + "<p style=\"font-size:12px;letter-spacing:0.08em;text-transform:uppercase;color:#007681;font-weight:700;margin:0 0 8px;\">IncluyeLab · Seguridad de cuenta</p>"
                + "<h1 style=\"font-size:20px;margin:0 0 12px;\">" + htmlEscape(titulo) + "</h1>"
                + "<p style=\"font-size:15px;line-height:1.5;margin:0 0 20px;\">" + htmlEscape(descripcion) + "</p>"
                + "<div style=\"background:#eef7f8;border:1px dashed #007681;border-radius:10px;padding:16px;text-align:center;margin:0 0 20px;\">"
                + "<span style=\"font-size:32px;font-weight:700;letter-spacing:8px;color:#00535c;\">" + htmlEscape(codigo) + "</span>"
                + "</div>"
                + "<p style=\"font-size:13px;color:#4a5d62;margin:0;\">Este código expira en <strong>" + minutosVigencia
                + " minutos</strong> y admite un único uso. Si no fuiste tú, puedes ignorar este correo.</p>"
                + "</div>";

        despacharCorreo(correoDestino, asunto, textoPlano, html);
    }

    /**
     * Envía una contraseña temporal directamente al correo registrado del titular
     * para que el técnico de soporte nunca visualice la credencial en pantalla.
     */
    public void enviarClaveTemporal(String destino, String claveTemporal, String numeroTicket, int minutosVigencia) {
        if (destino == null || destino.trim().isEmpty()) {
            throw new IllegalArgumentException("El correo de destino no es válido.");
        }
        String correoDestino = destino.trim();
        int vigenciaMinutos = minutosVigencia > 0
                ? minutosVigencia
                : Math.max(10, Configuracion.getInt(Configuracion.CLAVE_TEMPORAL_MINUTOS_VIGENCIA, 30));
        String ticketSeguro = numeroTicket == null || numeroTicket.trim().isEmpty() ? "N/A" : numeroTicket.trim();
        String asunto = "Contraseña temporal de recuperación · IncluyeLab";
        String titulo = "Recuperación de acceso a tu cuenta";
        String descripcion = "Soporte Técnico procesó tu solicitud (ticket " + ticketSeguro
                + ") y generó una contraseña temporal de un solo acceso.";

        String textoPlano = titulo + "\n\n"
                + descripcion + "\n\n"
                + "Tu contraseña temporal es: " + claveTemporal + "\n"
                + "Vence en " + vigenciaMinutos + " minutos y el sistema te pedirá definir una nueva clave al ingresar.\n\n"
                + "Si no solicitaste esta recuperación, repórtalo de inmediato.";

        String html = "<div style=\"font-family:Segoe UI,Arial,sans-serif;max-width:520px;margin:0 auto;padding:24px;border:1px solid #d7e3e6;border-radius:12px;color:#12252a;\">"
                + "<p style=\"font-size:12px;letter-spacing:0.08em;text-transform:uppercase;color:#007681;font-weight:700;margin:0 0 8px;\">IncluyeLab · Recuperación de cuenta</p>"
                + "<h1 style=\"font-size:20px;margin:0 0 12px;\">" + htmlEscape(titulo) + "</h1>"
                + "<p style=\"font-size:15px;line-height:1.5;margin:0 0 20px;\">" + htmlEscape(descripcion) + "</p>"
                + "<div style=\"background:#eef7f8;border:1px dashed #007681;border-radius:10px;padding:16px;text-align:center;margin:0 0 20px;\">"
                + "<span style=\"font-size:22px;font-weight:700;letter-spacing:2px;color:#00535c;\">" + htmlEscape(claveTemporal) + "</span>"
                + "</div>"
                + "<p style=\"font-size:13px;color:#4a5d62;margin:0;\">Esta contraseña expira en <strong>" + vigenciaMinutos
                + " minutos</strong> y deberás cambiarla obligatoriamente al iniciar sesión.</p>"
                + "</div>";

        despacharCorreo(correoDestino, asunto, textoPlano, html);
    }

    private void despacharCorreo(String correoDestino, String asunto, String textoPlano, String html) {
        String brevoApiKey = valor("BREVO_API_KEY");
        if (!brevoApiKey.isEmpty()) {
            enviarPorBrevoApi(brevoApiKey, correoDestino, asunto, textoPlano, html);
            return;
        }

        String host = valor("MAIL_HOST");
        if (!host.isEmpty()) {
            enviarPorSmtp(host, correoDestino, asunto, textoPlano);
            return;
        }

        throw new IllegalStateException(
                "El servicio de correo no está configurado. Define BREVO_API_KEY y BREVO_SENDER_EMAIL "
                        + "(por ejemplo, en variables de entorno o en ~/IncluyeLab/mail.properties).");
    }

    /**
     * Determina si la cuenta debe pasar por verificación 2FA por correo real durante el login.
     * Las cuentas demo ficticias de prueba académica y dominios reservados (.local, .invalid, .test, .example)
     * omiten el envío externo a menos que AUTH_2FA_FORCE_ALL=true.
     */
    public static boolean requiereDobleFactorLogin(String correo) {
        String enabled = valorEstatico("AUTH_2FA_ENABLED");
        if (!enabled.isEmpty() && !Boolean.parseBoolean(enabled)) {
            return false;
        }
        if (correo == null || correo.trim().isEmpty()) {
            return false;
        }
        String limpio = correo.trim().toLowerCase();
        String forceAll = valorEstatico("AUTH_2FA_FORCE_ALL");
        if (Boolean.parseBoolean(forceAll)) {
            return true;
        }
        if (CUENTAS_DEMO_SEMILLA.contains(limpio)) {
            return false;
        }
        return !(limpio.endsWith(".local")
                || limpio.endsWith(".invalid")
                || limpio.endsWith(".test")
                || limpio.endsWith(".example"));
    }

    private void enviarPorBrevoApi(
            String apiKey,
            String destino,
            String asunto,
            String textoPlano,
            String html) {
        String remitente = resolverRemitenteBrevo();
        String nombreRemitente = valor("BREVO_SENDER_NAME");
        if (nombreRemitente.isEmpty()) {
            nombreRemitente = Configuracion.getString(Configuracion.PORTAL_NOMBRE, "IncluyeLab");
        }
        String endpoint = valor("BREVO_API_URL");
        if (endpoint.isEmpty()) {
            endpoint = BREVO_ENDPOINT_DEFAULT;
        }

        String payload = "{"
                + "\"sender\":{\"name\":" + jsonString(nombreRemitente) + ",\"email\":" + jsonString(remitente) + "},"
                + "\"to\":[{\"email\":" + jsonString(destino) + "}],"
                + "\"subject\":" + jsonString(asunto) + ","
                + "\"textContent\":" + jsonString(textoPlano) + ","
                + "\"htmlContent\":" + jsonString(html)
                + "}";

        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(endpoint))
                    .timeout(HTTP_TIMEOUT)
                    .header("accept", "application/json")
                    .header("content-type", "application/json; charset=UTF-8")
                    .header("api-key", apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(payload, StandardCharsets.UTF_8))
                    .build();

            HttpResponse<String> response = HTTP_CLIENT.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            int status = response.statusCode();
            if (status < 200 || status >= 300) {
                System.err.println("[CorreoOtpService] Brevo API devolvió HTTP " + status + ": " + response.body());
                throw new IllegalStateException(
                        "El proveedor Brevo rechazó el envío (HTTP " + status + "). Verifica BREVO_API_KEY y que el correo remitente esté verificado.");
            }
        } catch (IllegalStateException ex) {
            throw ex;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("La solicitud a Brevo fue interrumpida al enviar el código OTP.", ex);
        } catch (IOException | RuntimeException ex) {
            throw new IllegalStateException("No se pudo conectar con Brevo API REST para entregar el código OTP.", ex);
        }
    }

    private void enviarPorSmtp(String host, String destino, String asunto, String textoPlano) {
        String usuario = valor("MAIL_USER");
        String clave = valor("MAIL_PASSWORD");
        String remitente = valor("MAIL_FROM");
        boolean autenticacion = booleano("MAIL_AUTH", true);
        if (remitente.isEmpty() || (autenticacion && (usuario.isEmpty() || clave.isEmpty()))) {
            throw new IllegalStateException(
                    "El envío SMTP no está completo. Define MAIL_HOST y MAIL_FROM; si MAIL_AUTH=true, define MAIL_USER y MAIL_PASSWORD.");
        }

        Properties props = new Properties();
        props.setProperty("mail.smtp.host", host);
        props.setProperty("mail.smtp.port", valor("MAIL_PORT").isEmpty() ? "587" : valor("MAIL_PORT"));
        props.setProperty("mail.smtp.auth", String.valueOf(autenticacion));
        props.setProperty("mail.smtp.starttls.enable", valor("MAIL_STARTTLS").isEmpty() ? "true" : valor("MAIL_STARTTLS"));
        props.setProperty("mail.smtp.connectiontimeout", "10000");
        props.setProperty("mail.smtp.timeout", "10000");
        props.setProperty("mail.smtp.writetimeout", "10000");

        Session session = autenticacion
                ? Session.getInstance(props, new Authenticator() {
                    @Override
                    protected PasswordAuthentication getPasswordAuthentication() {
                        return new PasswordAuthentication(usuario, clave);
                    }
                })
                : Session.getInstance(props);

        try {
            MimeMessage mensaje = new MimeMessage(session);
            mensaje.setFrom(new InternetAddress(remitente, "IncluyeLab", "UTF-8"));
            mensaje.setRecipient(Message.RecipientType.TO, new InternetAddress(destino));
            mensaje.setSubject(asunto, "UTF-8");
            mensaje.setText(textoPlano, "UTF-8");
            Transport.send(mensaje);
        } catch (Exception ex) {
            throw new IllegalStateException("No se pudo entregar el código OTP mediante SMTP.", ex);
        }
    }

    private String resolverRemitenteBrevo() {
        String sender = valor("BREVO_SENDER_EMAIL");
        if (sender.isEmpty()) {
            String mailFrom = valor("MAIL_FROM");
            if (!mailFrom.isEmpty() && !mailFrom.toLowerCase().endsWith(".local")) {
                sender = mailFrom;
            }
        }
        if (sender.isEmpty() || !sender.contains("@")) {
            throw new IllegalStateException(
                    "Falta BREVO_SENDER_EMAIL. Configura el correo verificado como remitente (Sender) en tu cuenta gratuita de Brevo.");
        }
        return sender;
    }

    private String valor(String nombre) {
        return valorEstatico(nombre);
    }

    private static String valorEstatico(String nombre) {
        String v = System.getenv(nombre);
        if (v == null || v.trim().isEmpty()) {
            v = System.getProperty(nombre, "");
        }
        if (v.trim().isEmpty()) {
            v = propiedadesExternas().getProperty(nombre, "");
        }
        return v.trim();
    }

    private boolean booleano(String nombre, boolean porDefecto) {
        String v = valor(nombre);
        return v.isEmpty() ? porDefecto : Boolean.parseBoolean(v);
    }

    private static Properties propiedadesExternas() {
        Path dbPath = Paths.get(System.getProperty("user.home"), "IncluyeLab", "db.properties");
        String rutaMail = System.getenv("INCLUYELAB_MAIL_CONFIG");
        if (rutaMail == null || rutaMail.trim().isEmpty()) {
            rutaMail = System.getProperty("INCLUYELAB_MAIL_CONFIG", "");
        }
        Path mailPath = rutaMail.trim().isEmpty()
                ? Paths.get(System.getProperty("user.home"), "IncluyeLab", "mail.properties")
                : Paths.get(rutaMail.trim());

        long dbMod = fechaModificacion(dbPath);
        long mailMod = fechaModificacion(mailPath);
        Properties cargado = archivoMail;
        if (cargado != null && dbMod == dbLastModified && mailMod == mailLastModified) {
            return cargado;
        }
        synchronized (CorreoOtpService.class) {
            dbMod = fechaModificacion(dbPath);
            mailMod = fechaModificacion(mailPath);
            if (archivoMail != null && dbMod == dbLastModified && mailMod == mailLastModified) {
                return archivoMail;
            }
            Properties props = new Properties();
            cargarSiExiste(props, dbPath);
            cargarSiExiste(props, mailPath);
            dbLastModified = dbMod;
            mailLastModified = mailMod;
            archivoMail = props;
            return props;
        }
    }

    private static long fechaModificacion(Path ruta) {
        if (ruta == null || !Files.isRegularFile(ruta)) {
            return -1L;
        }
        try {
            return Files.getLastModifiedTime(ruta).toMillis();
        } catch (IOException ex) {
            return -2L;
        }
    }

    private static void cargarSiExiste(Properties destino, Path ruta) {
        if (ruta != null && Files.isRegularFile(ruta)) {
            try (InputStream in = Files.newInputStream(ruta)) {
                destino.load(in);
            } catch (IOException ignored) {
                // Si el archivo no puede leerse, se reportará configuración faltante.
            }
        }
    }

    private static String jsonString(String valor) {
        if (valor == null) {
            return "null";
        }
        StringBuilder sb = new StringBuilder(valor.length() + 16).append('"');
        for (int i = 0; i < valor.length(); i++) {
            char c = valor.charAt(i);
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\b': sb.append("\\b"); break;
                case '\f': sb.append("\\f"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default:
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
            }
        }
        return sb.append('"').toString();
    }

    private static String htmlEscape(String valor) {
        if (valor == null) {
            return "";
        }
        return valor
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }
}
