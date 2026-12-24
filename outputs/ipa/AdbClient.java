// SPDX-License-Identifier: GPL-3.0-or-later
package dev.lab.tvdrop;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigInteger;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicInteger;
import javax.crypto.Cipher;

/**
 * Minimal pure-Java ADB-over-TCP client for talking to local adbd (127.0.0.1:5555)
 * without any PC or external dependency.
 */
final class AdbClient implements AutoCloseable {
    private static final int CMD_CNXN = 0x4e584e43;
    private static final int CMD_AUTH = 0x48545541;
    private static final int CMD_OPEN = 0x4e45504f;
    private static final int CMD_OKAY = 0x59414b4f;
    private static final int CMD_CLSE = 0x45534c43;
    private static final int CMD_WRTE = 0x45545257;

    private static final int AUTH_TYPE_TOKEN = 1;
    private static final int AUTH_TYPE_SIGNATURE = 2;
    private static final int AUTH_TYPE_RSAPUBLICKEY = 3;

    private static final int VERSION = 0x01000001;
    private static final int MAX_DATA = 256 * 1024;
    private static final int KEY_SIZE_WORDS = 64; // 2048-bit RSA = 64 x 32-bit words

    // PKCS#1 DigestInfo prefix for SHA-1 (required by adbd AUTH_TYPE_SIGNATURE)
    private static final byte[] SHA1_DIGEST_INFO_PREFIX = {
        0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e,
        0x03, 0x02, 0x1a, 0x05, 0x00, 0x04, 0x14
    };

    private final Socket socket;
    private final DataInputStream in;
    private final OutputStream out;
    private final Object writeLock = new Object();
    private final AtomicInteger nextLocalId = new AtomicInteger(1);
    private int maxPayload = MAX_DATA;
    private String banner = "";

    private static final class Packet {
        final int command;
        final int arg0;
        final int arg1;
        final byte[] payload;
        Packet(int command, int arg0, int arg1, byte[] payload) {
            this.command = command;
            this.arg0 = arg0;
            this.arg1 = arg1;
            this.payload = payload;
        }
    }

    static final class ShellResult {
        final byte[] stdout;
        final String text() {
            return new String(stdout, StandardCharsets.UTF_8);
        }
        ShellResult(byte[] stdout) {
            this.stdout = stdout;
        }
    }

    interface StatusListener {
        void onStatus(String message);
    }

    private AdbClient(Socket socket) throws IOException {
        this.socket = socket;
        this.in = new DataInputStream(socket.getInputStream());
        this.out = socket.getOutputStream();
    }

    String getBanner() {
        return banner;
    }

    static AdbClient connect(String host, int port, File keyDir, int timeoutMs, StatusListener listener)
            throws Exception {
        KeyPair keyPair = loadOrCreateKeyPair(keyDir);
        Socket sock = new Socket();
        sock.setTcpNoDelay(true);
        sock.connect(new InetSocketAddress(host, port), 6000);
        sock.setSoTimeout(timeoutMs);
        AdbClient client = new AdbClient(sock);
        try {
            byte[] identity = "host::features=shell_v2\0".getBytes(StandardCharsets.UTF_8);
            client.send(CMD_CNXN, VERSION, MAX_DATA, identity);
            boolean sentPubKey = false;
            boolean sentSig = false;
            while (true) {
                Packet p = client.recv();
                if (p.command == CMD_CNXN) {
                    client.maxPayload = Math.min(Math.max(p.arg1, 4096), MAX_DATA);
                    client.banner = new String(p.payload, StandardCharsets.UTF_8).replace("\0", "").trim();
                    return client;
                }
                if (p.command == CMD_AUTH && p.arg0 == AUTH_TYPE_TOKEN) {
                    if (!sentSig) {
                        byte[] sig = signAdbToken((RSAPrivateKey) keyPair.getPrivate(), p.payload);
                        client.send(CMD_AUTH, AUTH_TYPE_SIGNATURE, 0, sig);
                        sentSig = true;
                    } else if (!sentPubKey) {
                        byte[] pub = encodeAdbPublicKey((RSAPublicKey) keyPair.getPublic(), "tvdrop@localhost");
                        if (listener != null) {
                            listener.onStatus("请在手机弹窗中点击「允许」调试授权…");
                        }
                        client.send(CMD_AUTH, AUTH_TYPE_RSAPUBLICKEY, 0, pub);
                        sentPubKey = true;
                    } else {
                        throw new IOException("ADB 授权被拒绝或未响应");
                    }
                } else {
                    throw new IOException("意外的 ADB 握手包: 0x" + Integer.toHexString(p.command));
                }
            }
        } catch (Exception e) {
            client.close();
            throw e;
        }
    }

    ShellResult shell(String command) throws IOException {
        return shell(command, null, 120000);
    }

    ShellResult shell(String command, byte[] stdin, int timeoutMs) throws IOException {
        socket.setSoTimeout(timeoutMs);
        int localId = nextLocalId.getAndIncrement();
        byte[] dest = ("shell:" + command + "\0").getBytes(StandardCharsets.UTF_8);
        send(CMD_OPEN, localId, 0, dest);

        int remoteId = -1;
        ByteArrayOutputStream outBuf = new ByteArrayOutputStream();
        int stdinPos = 0;

        while (true) {
            Packet p = recv();
            if (p.arg1 != localId) {
                continue;
            }
            if (p.command == CMD_OKAY) {
                if (remoteId == -1) {
                    remoteId = p.arg0;
                }
                if (stdin != null && stdinPos < stdin.length) {
                    int chunk = Math.min(maxPayload, stdin.length - stdinPos);
                    byte[] slice = new byte[chunk];
                    System.arraycopy(stdin, stdinPos, slice, 0, chunk);
                    send(CMD_WRTE, localId, remoteId, slice);
                    stdinPos += chunk;
                }
            } else if (p.command == CMD_WRTE) {
                if (remoteId == -1) {
                    remoteId = p.arg0;
                }
                if (p.payload.length > 0) {
                    outBuf.write(p.payload);
                }
                send(CMD_OKAY, localId, remoteId, new byte[0]);
            } else if (p.command == CMD_CLSE) {
                send(CMD_CLSE, localId, p.arg0, new byte[0]);
                return new ShellResult(outBuf.toByteArray());
            }
        }
    }

    /**
     * Streams a large binary file directly into a remote command's stdin via base64
     * to avoid holding huge byte arrays in Android heap memory.
     */
    String shellStreamBase64(String command, InputStream rawIn, int chunkRawBytes, int timeoutMs)
            throws IOException {
        socket.setSoTimeout(timeoutMs);
        int localId = nextLocalId.getAndIncrement();
        byte[] dest = ("shell:" + command + "\0").getBytes(StandardCharsets.UTF_8);
        send(CMD_OPEN, localId, 0, dest);

        int remoteId = -1;
        boolean eofSent = false;
        ByteArrayOutputStream outBuf = new ByteArrayOutputStream();
        byte[] rawBuf = new byte[Math.max(3, (chunkRawBytes / 3) * 3)];
        Base64.Encoder encoder = Base64.getEncoder();

        while (true) {
            Packet p = recv();
            if (p.arg1 != localId) {
                continue;
            }
            if (p.command == CMD_OKAY) {
                if (remoteId == -1) {
                    remoteId = p.arg0;
                }
                if (!eofSent) {
                    int n = readUpTo(rawIn, rawBuf);
                    if (n > 0) {
                        byte[] toEncode = n == rawBuf.length ? rawBuf : trim(rawBuf, n);
                        byte[] b64 = encoder.encode(toEncode);
                        send(CMD_WRTE, localId, remoteId, b64);
                    } else {
                        send(CMD_WRTE, localId, remoteId, new byte[]{'\n'});
                        eofSent = true;
                    }
                }
            } else if (p.command == CMD_WRTE) {
                if (remoteId == -1) {
                    remoteId = p.arg0;
                }
                if (p.payload.length > 0) {
                    outBuf.write(p.payload);
                }
                send(CMD_OKAY, localId, remoteId, new byte[0]);
            } else if (p.command == CMD_CLSE) {
                send(CMD_CLSE, localId, p.arg0, new byte[0]);
                return new String(outBuf.toByteArray(), StandardCharsets.UTF_8);
            }
        }
    }

    private static int readUpTo(InputStream in, byte[] dst) throws IOException {
        int total = 0;
        while (total < dst.length) {
            int n = in.read(dst, total, dst.length - total);
            if (n < 0) break;
            total += n;
        }
        return total;
    }

    private static byte[] trim(byte[] src, int len) {
        byte[] out = new byte[len];
        System.arraycopy(src, 0, out, 0, len);
        return out;
    }

    private void send(int cmd, int arg0, int arg1, byte[] payload) throws IOException {
        int sum = 0;
        for (byte b : payload) {
            sum += (b & 0xff);
        }
        ByteBuffer header = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN);
        header.putInt(cmd);
        header.putInt(arg0);
        header.putInt(arg1);
        header.putInt(payload.length);
        header.putInt(sum);
        header.putInt(cmd ^ 0xffffffff);
        synchronized (writeLock) {
            out.write(header.array());
            if (payload.length > 0) {
                out.write(payload);
            }
            out.flush();
        }
    }

    private Packet recv() throws IOException {
        byte[] hdr = new byte[24];
        in.readFully(hdr);
        ByteBuffer b = ByteBuffer.wrap(hdr).order(ByteOrder.LITTLE_ENDIAN);
        int cmd = b.getInt();
        int arg0 = b.getInt();
        int arg1 = b.getInt();
        int len = b.getInt();
        b.getInt(); // checksum
        int magic = b.getInt();
        if (magic != (cmd ^ 0xffffffff)) {
            throw new IOException("ADB 包校验失败");
        }
        if (len < 0 || len > 16 * 1024 * 1024) {
            throw new IOException("ADB 负载长度异常: " + len);
        }
        byte[] payload = new byte[len];
        if (len > 0) {
            in.readFully(payload);
        }
        return new Packet(cmd, arg0, arg1, payload);
    }

    @Override
    public void close() {
        try {
            socket.close();
        } catch (IOException ignored) {
        }
    }

    private static KeyPair loadOrCreateKeyPair(File dir) throws Exception {
        File privFile = new File(dir, "tvdrop_adb.pk8");
        File pubFile = new File(dir, "tvdrop_adb.x509");
        if (privFile.isFile() && pubFile.isFile()) {
            KeyFactory kf = KeyFactory.getInstance("RSA");
            PrivateKey priv = kf.generatePrivate(new PKCS8EncodedKeySpec(readAll(privFile)));
            PublicKey pub = kf.generatePublic(new X509EncodedKeySpec(readAll(pubFile)));
            return new KeyPair(pub, priv);
        }
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
        kpg.initialize(2048);
        KeyPair kp = kpg.generateKeyPair();
        writeAll(privFile, kp.getPrivate().getEncoded());
        writeAll(pubFile, kp.getPublic().getEncoded());
        return kp;
    }

    private static byte[] signAdbToken(RSAPrivateKey privateKey, byte[] token) throws Exception {
        byte[] padded = new byte[256];
        padded[0] = 0x00;
        padded[1] = 0x01;
        int digestInfoLen = SHA1_DIGEST_INFO_PREFIX.length + token.length;
        int ffEnd = padded.length - 1 - digestInfoLen;
        for (int i = 2; i < ffEnd; i++) {
            padded[i] = (byte) 0xff;
        }
        padded[ffEnd] = 0x00;
        System.arraycopy(SHA1_DIGEST_INFO_PREFIX, 0, padded, ffEnd + 1, SHA1_DIGEST_INFO_PREFIX.length);
        System.arraycopy(token, 0, padded, ffEnd + 1 + SHA1_DIGEST_INFO_PREFIX.length, token.length);
        Cipher cipher = Cipher.getInstance("RSA/ECB/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, privateKey);
        return cipher.doFinal(padded);
    }

    /**
     * Encodes an RSA public key into Android's RSAPublicKey binary struct (524 bytes),
     * base64-encodes it, and appends user@host + NUL.
     */
    private static byte[] encodeAdbPublicKey(RSAPublicKey pub, String userHost) {
        BigInteger n = pub.getModulus();
        BigInteger r32 = BigInteger.ONE.shiftLeft(32);
        BigInteger n0inv = n.mod(r32).modInverse(r32).negate().mod(r32);
        BigInteger r = BigInteger.ONE.shiftLeft(2048);
        BigInteger rr = r.multiply(r).mod(n);

        ByteBuffer buf = ByteBuffer.allocate(524).order(ByteOrder.LITTLE_ENDIAN);
        buf.putInt(KEY_SIZE_WORDS);
        buf.putInt(n0inv.intValue());
        byte[] nBytes = toLeUnsigned(n, 256);
        byte[] rrBytes = toLeUnsigned(rr, 256);
        buf.put(nBytes);
        buf.put(rrBytes);
        buf.putInt(pub.getPublicExponent().intValue());

        String text = Base64.getEncoder().encodeToString(buf.array()) + " " + userHost + "\0";
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] toLeUnsigned(BigInteger v, int len) {
        byte[] be = v.toByteArray();
        byte[] out = new byte[len];
        for (int i = 0; i < len; i++) {
            int beIdx = be.length - 1 - i;
            if (beIdx >= 0) {
                out[i] = be[beIdx];
            }
        }
        return out;
    }

    private static byte[] readAll(File f) throws IOException {
        try (FileInputStream in = new FileInputStream(f);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
            return out.toByteArray();
        }
    }

    private static void writeAll(File f, byte[] data) throws IOException {
        try (FileOutputStream out = new FileOutputStream(f)) {
            out.write(data);
        }
    }
}
