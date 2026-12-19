package net.kdt.pojavlaunch.battlyworlds;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;

import java.util.Collections;

final class BattlyWorldsInviteQr {
    static final int SIZE = 640;

    private BattlyWorldsInviteQr() {}

    static int[] pixels(String code) throws WriterException {
        BitMatrix qr = new QRCodeWriter().encode(BattlyWorldsInviteLink.create(code),
                BarcodeFormat.QR_CODE, SIZE, SIZE,
                Collections.singletonMap(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M));
        int[] pixels = new int[SIZE * SIZE];
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                pixels[y * SIZE + x] = qr.get(x, y) ? 0xff000000 : 0xffffffff;
            }
        }
        return pixels;
    }
}
