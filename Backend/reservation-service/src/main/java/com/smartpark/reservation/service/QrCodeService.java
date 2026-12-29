package com.smartpark.reservation.service;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.qrcode.QRCodeWriter;
import com.smartpark.reservation.ReservationProperties;
import com.smartpark.reservation.entity.QrCode;
import com.smartpark.reservation.entity.Reservation;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Service;

/** Code = base64url(reservationRef|parkingId|spotId|début|fin) + "." + base64url(HMAC-SHA256). */
@Service
public class QrCodeService {

    private static final Base64.Encoder URL = Base64.getUrlEncoder().withoutPadding();

    private final SecretKeySpec key;

    public QrCodeService(ReservationProperties props) {
        this.key = new SecretKeySpec(props.qrSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    public QrCode generate(Reservation r, LocalDateTime now) {
        String content = String.join("|", r.getReservationRef(), r.getParkingId(), r.getSpotId(),
                r.getStartTime().toString(), r.getEndTime().toString());
        String payload = URL.encodeToString(content.getBytes(StandardCharsets.UTF_8));
        QrCode qr = new QrCode();
        qr.setReservation(r);
        qr.setCode(payload + "." + sign(payload));
        qr.setGeneratedAt(now);
        qr.setValidUntil(r.getEndTime());
        return qr;
    }

    public byte[] png(String code) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            MatrixToImageWriter.writeToStream(
                    new QRCodeWriter().encode(code, BarcodeFormat.QR_CODE, 400, 400), "PNG", out);
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("QR code non généré", e);
        }
    }

    private String sign(String payload) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            return URL.encodeToString(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
