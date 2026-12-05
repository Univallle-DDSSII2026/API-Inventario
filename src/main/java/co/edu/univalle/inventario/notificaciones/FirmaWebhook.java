package co.edu.univalle.inventario.notificaciones;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Locale;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Firma de las entregas: HMAC SHA-256 en hexadecimal de {@code <timestamp>.<cuerpo crudo>}. */
final class FirmaWebhook {

    private static final String ALGORITMO = "HmacSHA256";

    private FirmaWebhook() {
    }

    /**
     * Calcula la firma esperada.
     *
     * @param secreto secreto del callback
     * @param timestamp valor de {@code X-Timestamp} tal como llegó
     * @param cuerpo cuerpo crudo de la solicitud
     * @return HMAC SHA-256 en hexadecimal minúscula
     */
    static String calcular(String secreto, String timestamp, byte[] cuerpo) {
        try {
            Mac mac = Mac.getInstance(ALGORITMO);
            mac.init(new SecretKeySpec(secreto.getBytes(StandardCharsets.UTF_8), ALGORITMO));
            mac.update(timestamp.getBytes(StandardCharsets.UTF_8));
            mac.update((byte) '.');
            return HexFormat.of().formatHex(mac.doFinal(cuerpo));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("No se pudo calcular el HMAC SHA-256", e);
        }
    }

    /**
     * Compara la firma recibida con la esperada en tiempo constante.
     *
     * @param secreto secreto del callback
     * @param timestamp valor de {@code X-Timestamp} tal como llegó
     * @param cuerpo cuerpo crudo de la solicitud
     * @param firmaRecibida valor de {@code X-Signature}
     * @return {@code true} si coincide
     */
    static boolean coincide(String secreto, String timestamp, byte[] cuerpo, String firmaRecibida) {
        if (firmaRecibida == null) {
            return false;
        }
        byte[] esperada = calcular(secreto, timestamp, cuerpo).getBytes(StandardCharsets.UTF_8);
        byte[] recibida = firmaRecibida.trim().toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(esperada, recibida);
    }
}
