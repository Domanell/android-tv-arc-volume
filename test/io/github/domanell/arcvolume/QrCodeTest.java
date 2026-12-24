package io.github.domanell.arcvolume;

/**
 * Compares codes of a small, a middle and the largest version with stored ones. The stored codes
 * equal those of the Python qrcode library.
 */
public final class QrCodeTest {
    private QrCodeTest() {
    }

    public static void main(String[] args) {
        check(8, 4, 1422819345);
        check(180, 8, -1452180180);
        check(2236, QrCode.MAX_VERSION, 1140647614);
        System.out.println("QrCodeTest passed");
    }

    private static void check(int digitCount, int version, int hash) {
        StringBuilder digits = new StringBuilder();
        for (int i = 0; i < digitCount; i++) {
            digits.append((i * i + i / 7) % 10);
        }
        QrCode code = QrCode.encode(LogShare.PAGE, digits.toString());
        StringBuilder modules = new StringBuilder();
        for (int y = 0; y < code.size; y++) {
            for (int x = 0; x < code.size; x++) {
                modules.append(code.dark(x, y) ? '1' : '0');
            }
        }
        if (code.size != 17 + 4 * version || modules.toString().hashCode() != hash) {
            throw new AssertionError("wrong code for " + digitCount + " digits");
        }
    }
}
