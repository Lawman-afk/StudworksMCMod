package dev.studworks.instructions;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

/**
 * BrickLink Studio's {@code .io} file: a zip whose entries are locked with the classic zip password scheme (Studio's
 * well-known password), holding the model as LDraw text ({@code model.ldr}; some versions also {@code model2.ldr}).
 * Java's zip reader can't open locked entries, so this reads the central directory and unlocks the entry itself.
 */
final class StudioFile {
    private static final byte[] PASSWORD = "soho0909".getBytes(StandardCharsets.US_ASCII);
    private static final int[] CRC = new int[256];

    static {
        for (int n = 0; n < 256; n++) {
            int c = n;
            for (int k = 0; k < 8; k++) {
                c = (c & 1) != 0 ? 0xEDB88320 ^ (c >>> 1) : c >>> 1;
            }
            CRC[n] = c;
        }
    }

    private StudioFile() {}

    /** The model's LDraw text. */
    static String model(byte[] zip) throws IOException {
        ByteBuffer b = ByteBuffer.wrap(zip).order(ByteOrder.LITTLE_ENDIAN);
        int eocd = -1;
        for (int i = zip.length - 22; i >= Math.max(0, zip.length - 65557); i--) {
            if (b.getInt(i) == 0x06054b50) {
                eocd = i;
                break;
            }
        }
        if (eocd < 0) {
            throw new IOException("not a Studio file (no zip directory)");
        }
        int entries = b.getShort(eocd + 10) & 0xFFFF;
        int at = b.getInt(eocd + 16);
        byte[] best = null;
        for (int e = 0; e < entries; e++) {
            if (b.getInt(at) != 0x02014b50) {
                throw new IOException("broken zip directory");
            }
            int flags = b.getShort(at + 8) & 0xFFFF, method = b.getShort(at + 10) & 0xFFFF;
            int packed = b.getInt(at + 20), size = b.getInt(at + 24);
            int nameLen = b.getShort(at + 28) & 0xFFFF, extraLen = b.getShort(at + 30) & 0xFFFF, commentLen = b.getShort(at + 32) & 0xFFFF;
            int local = b.getInt(at + 42);
            String name = new String(zip, at + 46, nameLen, StandardCharsets.UTF_8);
            at += 46 + nameLen + extraLen + commentLen;
            if (!name.equalsIgnoreCase("model.ldr") && !(best == null && name.toLowerCase().endsWith(".ldr"))) {
                continue;
            }
            int dataAt = local + 30 + (b.getShort(local + 26) & 0xFFFF) + (b.getShort(local + 28) & 0xFFFF);
            byte[] data = new byte[packed];
            System.arraycopy(zip, dataAt, data, 0, packed);
            if ((flags & 1) != 0) {
                data = unlock(data);
            }
            byte[] plain = method == 8 ? inflate(data, size) : data;
            best = plain;
            if (name.equalsIgnoreCase("model.ldr")) {
                break;
            }
        }
        if (best == null) {
            throw new IOException("no model in the Studio file");
        }
        return new String(best, StandardCharsets.UTF_8);
    }

    /** The classic zip lock: three keys stirred by the password, then by each plain byte. */
    private static byte[] unlock(byte[] data) {
        int[] k = {305419896, 591751049, 878082192};
        for (byte p : PASSWORD) {
            stir(k, p & 0xFF);
        }
        byte[] out = new byte[Math.max(0, data.length - 12)];
        for (int i = 0; i < data.length; i++) {
            int t = (k[2] | 2) & 0xFFFF;
            int c = (data[i] ^ ((t * (t ^ 1)) >>> 8)) & 0xFF;
            stir(k, c);
            if (i >= 12) {
                out[i - 12] = (byte) c;                      // (the first 12 bytes are the lock's own header)
            }
        }
        return out;
    }

    private static void stir(int[] k, int c) {
        k[0] = crc(k[0], c);
        k[1] = (k[1] + (k[0] & 0xFF)) * 134775813 + 1;
        k[2] = crc(k[2], k[1] >>> 24);
    }

    private static int crc(int crc, int c) {
        return (crc >>> 8) ^ CRC[(crc ^ c) & 0xFF];
    }

    private static byte[] inflate(byte[] data, int size) throws IOException {
        Inflater inf = new Inflater(true);
        inf.setInput(data);
        ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(size, 1024));
        byte[] buf = new byte[8192];
        try {
            while (!inf.finished()) {
                int n = inf.inflate(buf);
                if (n == 0 && (inf.needsInput() || inf.needsDictionary())) {
                    break;
                }
                out.write(buf, 0, n);
            }
        } catch (DataFormatException e) {
            throw new IOException("the Studio file's model couldn't be unpacked (a newer Studio format?)", e);
        } finally {
            inf.end();
        }
        return out.toByteArray();
    }
}
